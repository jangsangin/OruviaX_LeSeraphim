package com.mi.oruviax.scopes

/** Data-only names for matching old and current wallet screens without loading hook classes. */
internal const val WALLET_SWIPE = "com.nearme.wallet.nfc.ui.NfcConsumeActivity"

internal object WalletTargets {
    const val MARKETING = "com.finshell.homepage.operate.HomePageActionController"
    const val SURVEY = "com.finshell.questionnaire.QuestionnaireViewModel"
    const val SPLASH = "com.finshell.homepage.splash.SplashCacheController"
    const val RESPONSE = "com.nearme.domain.rsp.LaunchScreenRspVo"
    const val CHANNEL = "com.nearme.wallet.main.domain.rsp.ChannelRspVo"
    const val INDEX = "com.finshell.homepage.adapter.IndexDataAdapter"
    const val HEAD = "com.finshell.homepage.adapter.viewholder.HeadAdViewHolder"
    const val BASE = "com.chad.library.adapter.base.temp.BaseMultiItemAdapter"
    val adapters = listOf("com.finshell.quickcardpkg.view.list.DcpMainIndexAdapter",
        "com.finshell.quickcardpkg.view.list.QuickCardPkgAdapter")
    val bars = listOf(
        Triple("com.finshell.doubleclick.view.dcpbusiness.DcpActionBarBusiness", "j", "m"),
        Triple("com.finshell.quickcardpkg.view.qcpuibusiness.QcpActionBarBusiness", "i", "k"),
    )
}

internal object WalletImageTargets {
    const val CIRCLE = "com.finshell.finui.widget.imageview.CircleNetworkImageView"
    const val HOLDER = "com.nearme.pay.business.cardpackage.adapter.CardPackageListAdapter\$a"
    const val MODEL = "com.nearme.bean.ModelData"
    const val CARD = "com.nearme.wallet.db.NfcCard"
    const val FRAME = "com.nearme.pay.business.consume.cardframe.e"
    const val QUICK = "com.nearme.pay.business.consume.card.quick.QuickPkgCardViewBehavior"
    const val DRAGONFLY = "com.nearme.pay.dragonfly.widget.DragonflyConsumeCardsFrameController"
}
