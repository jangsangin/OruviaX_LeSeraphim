package com.mi.oruviax.scopes

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.util.SparseArray
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.mi.oruviax.R
import com.mi.oruviax.launcher.icons.method
import com.mi.oruviax.systemui.compat.ModernReflect
import io.github.libxposed.api.XposedInterface
import java.lang.ref.WeakReference
import java.lang.reflect.Proxy
import java.util.WeakHashMap
import kotlin.math.roundToInt

internal fun titleDividerOpacity(
    animating: Boolean, expanded: Boolean, expanding: Boolean, height: Int, totalHeight: Int,
): Float = when {
    !animating -> if (expanded) 1f else 0f
    height < 0 || totalHeight <= 0 -> if (expanding) 0f else 1f
    else -> (height.toFloat() / totalHeight).coerceIn(0f, 1f)
}

/** Render Settings preferences inside a single COUI card. Each row keeps its native press mask. */
@SuppressLint("DiscouragedApi")
internal class SettingsNativeAppInfoPanel(
    private val context: Context,
    private val host: AppHost,
    private val strings: Context,
    private val bindCopy: (View, InfoField) -> Unit,
) : AppInfoSurface {
    private fun resource(name: String, type: String) = context.resources.getIdentifier(name, type, Hosts.Settings)
    private val holderType = type("androidx.preference.PreferenceViewHolder")
    private val holderConstructor = holderType.getDeclaredConstructor(View::class.java).apply { isAccessible = true }
    private val resetHolder = holderType.method("resetState")
    private val adapterType = type("com.coui.appcompat.expandable.COUIExpandableRecyclerAdapter")
    private val jump = type("com.oplus.settings.widget.preference.SettingsSimpleJumpPreference")
    private val indicator = resource("expand_list_item_indicator", "id")
    private val rotating = resource("settings_professional_mode_preference_layout", "layout").takeIf {
        it != 0 && indicator != 0 && host.type("com.coui.appcompat.rotateview.COUIRotateView") != null
    }
    private val headerLayout = rotating ?: resource("jump_preference_simple_layout_no_icon", "layout")
    private val dataLayout = resource("jump_preference_simple_layout_summary_vertical", "layout")
    private val header = model(0, R.string.settings_app_info_card_title, headerLayout)
    private val rows = InfoField.entries.map {
        model(it.ordinal + 1, it.label, dataLayout).also { row ->
            row.javaClass.method("setJumpImageVisible", BOOL)?.invoke(row, false)
            call(row, "setSummary", strings.getString(R.string.settings_app_info_unknown))
        }
    }
    override val models = listOf(header) + rows

    private fun model(order: Int, label: Int, layout: Int): Any {
        require(layout != 0)
        return ModernReflect.newInstance(jump, context).also {
            call(it, "setKey", "oruviax_app_info_$order")
            call(it, "setTitle", strings.getString(label))
            call(it, "setLayoutResource", layout)
            call(it, "setOrder", order)
            call(it, "setPersistent", false)
            call(it, "setIconSpaceReserved", false)
            call(it, "setSelectable", true)
            call(it, "setVisible", false)
        }
    }

    override fun update(field: InfoField, value: String) {
        val row = rows[field.ordinal]
        call(row, "setSummary", value)
        refreshRow(row)
    }

    override val view = ModernReflect.newInstance(type("com.coui.appcompat.cardlist.COUICardListSelectedItemLayout"), context) as LinearLayout
    private val list = ModernReflect.newInstance(type("com.coui.appcompat.expandable.COUIExpandableRecyclerView"), context) as ViewGroup
    private val holders = WeakHashMap<Any, Any>()
    private val rowPadding = WeakHashMap<View, IntArray>()
    private var cardTopInset = 0
    private var cardBottomInset = 0
    private val observers = mutableListOf<Any>()
    private val main = Handler(Looper.getMainLooper())
    private var expanded = false
    private var disposed = false
    private var refreshPending = false
    private var dividerFadeAvailable = true
    private var headerView: WeakReference<View>? = null
    private val titleDividerPaint = Paint()
    private val decoration = ModernReflect.newInstance(type("androidx.recyclerview.widget.COUIRecyclerView\$COUIDividerItemDecoration"), context)
    private var attachListener: View.OnAttachStateChangeListener? = null

    init {
        // Check the callbacks before handing the adapter to the host. If a ROM changes
        // the contract, construction can still choose the compatible renderer.
        val holder = type("androidx.recyclerview.widget.RecyclerView\$ViewHolder")
        check(adapterType.method("onBindGroupView", INT, BOOL, holder) != null)
        check(adapterType.method("onBindChildView", INT, INT, BOOL, holder) != null)
        check(jump.method("onBindViewHolder", holderType) != null)
        // Keep all four corners on the outer surface throughout the animation.
        view.orientation = LinearLayout.VERTICAL
        view.isSaveFromParentEnabled = false
        call(view, "setPositionInGroup", 4)
        cardTopInset = view.paddingTop
        cardBottomInset = view.paddingBottom
        view.setPaddingRelative(view.paddingStart, 0, view.paddingEnd, 0)
        call(view, "consumeDispatchingEventForState", false)
        view.isClickable = false
        call(view, "setBackgroundAnimationEnabled", false)
        list.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        list.isNestedScrollingEnabled = false
        list.overScrollMode = View.OVER_SCROLL_NEVER
        list.isVerticalScrollBarEnabled = false
        list.javaClass.method("setEnablePointerDownAction", BOOL)?.invoke(list, false)
        call(list, "setLayoutManager", ModernReflect.newInstance(type("androidx.recyclerview.widget.COUILinearLayoutManager"), context))
        host.bind("App info dividers") { hookDividers(host, decoration.javaClass) }
        dividerInstances[decoration] = WeakReference(this)
        call(list, "addItemDecoration", decoration)
        call(list, "setAdapter", adapter())
        call(list, "setOnGroupClickListener", proxy(type("com.coui.appcompat.expandable.COUIExpandableRecyclerView\$OnGroupClickListener")) { name, _ ->
            if (name != "onGroupClick") null else if (disposed || !host.enabled(Option.AppInformation)) true else {
                changeState(!expanded, true)
                // The official component owns expansion, reversal, clipping, height, and opacity.
                false
            }
        })
        view.addView(list)
        attachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                // Settings finalizes its page theme after creating the preference models.
                // Resolve the card surface from the attached page, not the early fragment theme.
                val pageContext = (view.parent as? View)?.context ?: view.context
                val colorAttribute = pageContext.resources.getIdentifier("couiColorCardBackground", "attr", pageContext.packageName)
                if (colorAttribute == 0) return
                val colors = pageContext.obtainStyledAttributes(intArrayOf(colorAttribute))
                val color = try { colors.getColor(0, 0) } finally { colors.recycle() }
                host.bind("Settings card theme") { call(view, "refreshCardBg", color) }
            }
            override fun onViewDetachedFromWindow(v: View) {
                view.javaClass.method("resetBackgroundAnimation")?.invoke(view)
                finishAnimations()
            }
        }.also(view::addOnAttachStateChangeListener)
    }

    override fun collapse() {
        if (disposed || !expanded) return
        finishAnimations()
        changeState(false, false)
        call(connector(), "collapseGroup", 0)
    }

    private fun refreshRow(preference: Any) {
        if (disposed || !holders.containsValue(preference)) return
        // Rebinding during the official dummy-view animation would invalidate its cached holders.
        val connector = connector()
        if (connector.javaClass.method("isAllAnimatorEnd")?.invoke(connector) == false) {
            if (!refreshPending) {
                refreshPending = true
                main.postDelayed({
                    refreshPending = false
                    host.bind("Refresh app information rows") { refreshAll() }
                }, 50L)
            }
            return
        }
        holders.entries.toList().filter { it.value === preference }.forEach { bind(it.key, preference) }
    }

    override fun release() {
        disposed = true
        main.removeCallbacksAndMessages(null)
        view.javaClass.method("resetBackgroundAnimation")?.invoke(view)
        finishAnimations()
        attachListener?.let(view::removeOnAttachStateChangeListener)
        attachListener = null
        host.bind("Remove group click listener") { call(list, "setOnGroupClickListener", null) }
        host.bind("Detach Settings adapter") { detachAdapter() }
        host.bind("Detach Settings divider") { call(list, "removeItemDecoration", decoration) }
        dividerInstances.remove(decoration)
        holders.clear()
        rowPadding.clear()
        headerView = null
        observers.clear()
    }

    private fun detachAdapter() {
        val oldConnector = ModernReflect.getObjectField(list, "mConnector")
        // Both COUI overloads reject a null adapter: the expandable overload constructs
        // a connector and immediately dereferences it; the RecyclerView overload throws.
        // A nonvirtual parent call performs real RecyclerView recycling and observer
        // cleanup while the old expandable adapter is still available to its callbacks.
        val setter = type("androidx.recyclerview.widget.RecyclerView").getMethod(
            "setAdapter", type("androidx.recyclerview.widget.RecyclerView\$Adapter"))
        host.api.getInvoker(setter)
            .setType(XposedInterface.Invoker.Type.ORIGIN)
            .invokeSpecial(list, *arrayOfNulls<Any>(1))
        if (oldConnector != null) {
            val oldAdapter = ModernReflect.getObjectField(oldConnector, "mExpandableListAdapter")
            if (oldAdapter != null) {
                val observer = ModernReflect.getObjectField(oldConnector, "mDataSetObserver")
                call(oldAdapter, "unregisterAdapterDataObserver", observer)
            }
            // Do not call setExpandableListAdapter(null): it also dereferences null.
            ModernReflect.setObjectField(oldConnector, "mExpandableListAdapter", null)
        }
        ModernReflect.setObjectField(list, "mAdapter", null)
        ModernReflect.setObjectField(list, "mConnector", null)
        view.removeView(list)
    }

    private fun refreshAll() {
        if (!disposed) rows.forEach(::refreshRow)
    }

    private fun changeState(value: Boolean, animate: Boolean) {
        if (expanded == value) return
        expanded = value
        // Leave the header's native release animation running during expansion.
        headerView?.get()?.let { updateHeader(it, animate) }
    }

    private fun updateHeader(root: View, animate: Boolean) {
        root.stateDescription = strings.getString(
            if (expanded) R.string.settings_app_info_expanded else R.string.settings_app_info_collapsed)
        val arrow = root.findViewById<View>(indicator)
        if (arrow != null) {
            if (arrow.javaClass.method("isExpanded")?.invoke(arrow) == expanded) return
            arrow.animate().cancel()
            arrow.javaClass.method("setExpanded", BOOL, BOOL)?.invoke(arrow, expanded, animate)
        } else {
            val icon = if (expanded) "coui_component_expand_arrow_drop_up" else "coui_component_expand_arrow_drop_down"
            val drawable = resource(icon, "drawable")
            if (drawable != 0) {
                val image = context.getDrawable(drawable)
                header.javaClass.method("setJump", android.graphics.drawable.Drawable::class.java)?.invoke(header, image)
                root.findViewById<android.widget.ImageView>(resource("coui_jump", "id"))?.setImageDrawable(image)
            }
        }
    }

    private fun adapter(): Any = proxy(adapterType) { name, args ->
        when (name) {
            "getGroupCount", "getGroupTypeCount" -> 1
            "getChildrenCount" -> rows.size
            "getChildTypeCount" -> 1
            "getGroupType", "getChildType" -> 0
            "getGroupId", "getCombinedGroupId" -> 0L
            "getChildId" -> (args!![1] as Int).toLong() + 1L
            "getCombinedChildId" -> Long.MIN_VALUE or (args!![1] as Long)
            "getGroup" -> header
            "getChild" -> rows[args!![1] as Int]
            "areAllItemsEnabled", "hasStableIds", "isChildSelectable" -> true
            "isEmpty" -> false
            "onCreateGroupView" -> createHolder(args!![0] as ViewGroup, header, true)
            "onCreateChildView" -> createHolder(args!![0] as ViewGroup, rows.first(), false)
            "onBindGroupView" -> { bind(args!![2]!!, header); null }
            "onBindChildView" -> { bind(args!![3]!!, rows[args[1] as Int]); null }
            "onGroupExpanded" -> { changeState(true, true); null }
            "onGroupCollapsed" -> { changeState(false, true); null }
            "registerAdapterDataObserver" -> { observers.add(args!![0]!!); null }
            "unregisterAdapterDataObserver" -> { observers.remove(args!![0]); null }
            "onViewRecycled" -> {
                val holder = args!![0]!!
                recycleBoundAppInfoHolder(holders, holder) { boundHolder ->
                    val root = ModernReflect.getObjectField(boundHolder, "itemView") as View
                    root.setOnLongClickListener(null)
                    root.isLongClickable = false
                    if (headerView?.get() === root) headerView = null
                    root.javaClass.method("resetBackgroundAnimation")?.invoke(root)
                }
                null
            }
            "setHasStableIds", "onRestoreView" -> null
            else -> error("Unsupported native expandable callback: $name")
        }
    }

    private fun createHolder(parent: ViewGroup, preference: Any, isHeader: Boolean): Any {
        val layout = call(preference, "getLayoutResource") as Int
        val root = LayoutInflater.from(context).inflate(layout, parent, false)
        if (isHeader) {
            root.javaClass.method("setPositionInGroup", INT)?.invoke(root, 2)
            rememberPadding(root)
            root.setPaddingRelative(root.paddingStart, root.paddingTop + cardTopInset,
                root.paddingEnd, root.paddingBottom + cardBottomInset)
            root.measure(View.MeasureSpec.makeMeasureSpec(context.resources.displayMetrics.widthPixels, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            // The native expansion requires the group to end before the list's lower edge.
            list.minimumHeight = root.measuredHeight + 1
        }
        return holderConstructor.newInstance(root)
    }

    private fun bind(holder: Any, preference: Any) {
        resetHolder?.invoke(holder)
        call(preference, "onBindViewHolder", holder)
        val root = ModernReflect.getObjectField(holder, "itemView") as View
        root.javaClass.method("setPositionInGroup", INT)?.invoke(root, 2)
        rememberPadding(root)
        applyRowInsets(root, preference)
        // Keep the shared card surface while each native row owns its press mask.
        root.javaClass.method("setBackgroundAnimationEnabled", BOOL)?.let { enable ->
            root.background = null
            if (holders[holder] !== preference) root.javaClass.method("resetBackgroundAnimation")?.invoke(root)
            root.javaClass.method("consumeDispatchingEventForState", BOOL)?.invoke(root, false)
            enable.invoke(root, true)
        }
        if (preference === header) {
            headerView = WeakReference(root)
            updateHeader(root, false)
        } else {
            bindCopy(root, InfoField.entries[rows.indexOf(preference)])
        }
        holders[holder] = preference
    }

    private fun rememberPadding(root: View) {
        if (root !in rowPadding) {
            rowPadding[root] = intArrayOf(root.paddingStart, root.paddingTop, root.paddingEnd, root.paddingBottom)
        }
    }

    private fun applyRowInsets(root: View, preference: Any) {
        val padding = rowPadding[root] ?: return
        val top = if (preference === header) cardTopInset else 0
        val bottom = if (preference === header || preference === rows.lastOrNull()) cardBottomInset else 0
        root.setPaddingRelative(padding[0], padding[1] + top, padding[2], padding[3] + bottom)
    }

    private fun connector(): Any = requireNotNull(ModernReflect.getObjectField(list, "mConnector"))

    private fun titleDividerOpacity(): Float {
        val group = requireNotNull(call(connector(), "getGroupInfo", 0))
        return titleDividerOpacity(
            animating = ModernReflect.getObjectField(group, "animating") as Boolean,
            expanded = expanded,
            expanding = ModernReflect.getObjectField(group, "expanding") as Boolean,
            height = ModernReflect.getObjectField(group, "dummyHeight") as Int,
            totalHeight = ModernReflect.getObjectField(group, "totalHeight") as Int,
        )
    }

    private fun drawDividers(canvas: Canvas, draw: () -> Any?): Any? {
        if (!dividerFadeAvailable) return draw()
        val frame = runCatching {
            val opacity = titleDividerOpacity()
            val root = headerView?.get()
            if (opacity >= 1f || root == null || root.parent !== list) null else {
                val top = (root.y + root.height).toInt().toFloat()
                val stroke = maxOf(1, call(decoration, "getDividerStrokeWidth") as Int)
                val rtl = root.layoutDirection == View.LAYOUT_DIRECTION_RTL
                val left = (root.x + if (rtl) root.paddingEnd else root.paddingStart).toInt().toFloat()
                val right = (root.x + root.width - if (rtl) root.paddingStart else root.paddingEnd).toInt().toFloat()
                titleDividerPaint.set(call(decoration, "getPaint") as Paint)
                val pressPosition = ModernReflect.getObjectField(decoration, "mPressDividerPos") as Int
                val alphaField = if (pressPosition == 0 || pressPosition == 1) "mPressDividerAlpha" else "mOriginAlpha"
                titleDividerPaint.alpha = ((ModernReflect.getObjectField(decoration, alphaField) as Int) * opacity).roundToInt()
                DividerFrame(top, top + stroke, left, right, list.width.toFloat())
            }
        }.getOrElse {
            dividerFadeAvailable = false
            host.bind("Title divider fade") { throw it }
            null
        } ?: return draw()
        // Draw the body separators unchanged, excluding only the header separator's pixel band.
        // Never change the shared native paint: the dummy body uses it during the same animation.
        val bodySave = canvas.save()
        val result: Any?
        try {
            canvas.clipOutRect(0f, frame.top, frame.width, frame.bottom)
            result = draw()
        } finally {
            canvas.restoreToCount(bodySave)
        }
        // Only the header uses a separate copy of COUI's paint. Native body rendering runs
        // exactly once, with its original color, alpha, press feedback and animation untouched.
        canvas.drawRect(frame.left, frame.top, frame.right, frame.bottom, titleDividerPaint)
        return result
    }

    private data class DividerFrame(val top: Float, val bottom: Float, val left: Float, val right: Float, val width: Float)

    private fun finishAnimations() {
        runCatching {
            val animations = ModernReflect.getObjectField(connector(), "animatorSparseArray") as SparseArray<*>
            for (animation in List(animations.size()) { animations.valueAt(it) }) {
                // Finish with the official completion callbacks, leaving no dummy row after detach.
                (animation as? android.animation.Animator)?.end()
            }
        }.onFailure { host.bind("Finish app info animations") { throw it } }
    }

    private fun type(name: String) = host.require(name)
    private fun call(owner: Any, name: String, vararg args: Any?) = ModernReflect.callMethod(owner, name, *args)

    companion object {
        private val dividerInstances = WeakHashMap<Any, WeakReference<SettingsNativeAppInfoPanel>>()

        private fun hookDividers(host: AppHost, divider: Class<*>) {
            divider.declaredMethods.filter {
                it.returnType == INT && it.parameterCount in 1..2 &&
                    (it.name == "getDividerInsetStart" || it.name == "getDividerInsetEnd")
            }.forEach { method ->
                host.around(method) { chain ->
                    if (dividerInstances[chain.thisObject]?.get() == null) chain.proceed() else {
                        val root = if (method.parameterCount == 1) {
                            chain.getArg(0)?.let { ModernReflect.getObjectField(it, "itemView") as? View }
                        } else {
                            (chain.getArg(0) as? ViewGroup)?.getChildAt(chain.getArg(1) as Int)
                        }
                        if (root == null) chain.proceed() else if (method.name == "getDividerInsetStart") root.paddingStart else root.paddingEnd
                    }
                }
            }
            val draw = divider.declaredMethods.single { it.name == "onDrawOver" && it.parameterCount == 3 }
            host.around(draw) { chain ->
                val panel = dividerInstances[chain.thisObject]?.get()
                if (panel == null) chain.proceed() else panel.drawDividers(chain.getArg(0) as Canvas) { chain.proceed() }
            }
        }

        private fun proxy(type: Class<*>, action: (String, Array<out Any?>?) -> Any?): Any =
            Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { target, method, args ->
                when (method.name) {
                    "hashCode" -> System.identityHashCode(target)
                    "equals" -> target === args?.get(0)
                    "toString" -> "OruviaX native ${type.simpleName}"
                    else -> action(method.name, args)
                }
            }
    }
}

internal inline fun <H : Any, P : Any> recycleBoundAppInfoHolder(
    bindings: MutableMap<H, P>,
    holder: H,
    recycle: (H) -> Unit,
) {
    // COUI also forwards animation-only DummyView holders to this callback.
    if (bindings.remove(holder) == null) return
    recycle(holder)
}
