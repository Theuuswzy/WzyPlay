package com.wzyplay.store.platform

import android.app.Activity
import android.content.Context
import com.unity3d.ads.IUnityAdsInitializationListener
import com.unity3d.ads.IUnityAdsLoadListener
import com.unity3d.ads.IUnityAdsShowListener
import com.unity3d.ads.UnityAds
import com.unity3d.ads.UnityAdsShowOptions

object UnitySupport {
    const val GAME_ID = "800545828"
    const val PLACEMENT_ID = "Rewarded_Android"

    fun showOptionalSupportAd(
        context: Context,
        activity: Activity?,
        onStatus: (String) -> Unit,
    ) {
        if (activity == null) {
            onStatus("Não foi possível abrir o anúncio agora.")
            return
        }

        val loadAndShow = {
            onStatus("Carregando anúncio opcional...")
            UnityAds.load(
                PLACEMENT_ID,
                object : IUnityAdsLoadListener {
                    override fun onUnityAdsAdLoaded(placementId: String) {
                        UnityAds.show(
                            activity,
                            placementId,
                            UnityAdsShowOptions(),
                            object : IUnityAdsShowListener {
                                override fun onUnityAdsShowFailure(
                                    placementId: String,
                                    error: UnityAds.UnityAdsShowError,
                                    message: String,
                                ) {
                                    onStatus("Não foi possível exibir o anúncio: $message")
                                }

                                override fun onUnityAdsShowStart(placementId: String) {}
                                override fun onUnityAdsShowClick(placementId: String) {}

                                override fun onUnityAdsShowComplete(
                                    placementId: String,
                                    state: UnityAds.UnityAdsShowCompletionState,
                                ) {
                                    onStatus("Obrigado por apoiar o WzyPlay!")
                                }
                            },
                        )
                    }

                    override fun onUnityAdsFailedToLoad(
                        placementId: String,
                        error: UnityAds.UnityAdsLoadError,
                        message: String,
                    ) {
                        onStatus("Sem anúncio disponível no momento. Obrigado pelo apoio!")
                    }
                },
            )
        }

        if (UnityAds.isInitialized) {
            loadAndShow()
        } else {
            onStatus("Inicializando suporte opcional...")
            UnityAds.initialize(
                context.applicationContext,
                GAME_ID,
                false,
                object : IUnityAdsInitializationListener {
                    override fun onInitializationComplete() {
                        loadAndShow()
                    }

                    override fun onInitializationFailed(
                        error: UnityAds.UnityAdsInitializationError,
                        message: String,
                    ) {
                        onStatus("Não foi possível inicializar agora: $message")
                    }
                },
            )
        }
    }
}
