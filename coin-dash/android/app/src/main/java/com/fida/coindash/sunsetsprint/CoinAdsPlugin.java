package com.fida.coindash.sunsetsprint;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.google.android.gms.ads.AdError;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.MobileAds;
import com.google.android.gms.ads.interstitial.InterstitialAd;
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback;
import com.google.android.gms.ads.rewarded.RewardedAd;
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback;
import com.google.android.ump.ConsentForm;
import com.google.android.ump.ConsentInformation;
import com.google.android.ump.ConsentRequestParameters;
import com.google.android.ump.UserMessagingPlatform;

/**
 * Google AdMob bridge for Coin Dash: Sunset Sprint.
 *
 * TEST AD UNITS (Google's official test ids) — the closed test runs on these.
 * WHEN FIDA'S REAL ADMOB ACCOUNT EXISTS:
 *   1. Replace the four TEST ids below with the real ad unit ids.
 *   2. Replace the AdMob app id meta-data in AndroidManifest.xml.
 *   3. Rebuild. Nothing else changes.
 */
@CapacitorPlugin(name = "CoinAds")
public class CoinAdsPlugin extends Plugin {

    // ===== TEST AD UNIT IDS — replace with real ids later (see class doc) =====
    private static final String BANNER_UNIT_ID = "ca-app-pub-3940256099942544/6300978111";
    private static final String INTERSTITIAL_UNIT_ID = "ca-app-pub-3940256099942544/1033173712";
    private static final String REWARDED_UNIT_ID = "ca-app-pub-3940256099942544/5224354917";
    // ==========================================================================

    private RewardedAd rewardedAd;
    private InterstitialAd interstitialAd;
    private AdView bannerView;
    private boolean initialized = false;

    @PluginMethod
    public void initialize(PluginCall call) {
        try {
            Activity activity = getActivity();
            if (activity == null) {
                call.resolve();
                return;
            }
            activity.runOnUiThread(() -> {
                try {
                    if (!initialized) {
                        initialized = true;
                        requestConsentThenInit(activity);
                    }
                } catch (Exception ignored) {
                    // Ads unavailable — the game continues without them.
                }
                call.resolve();
            });
        } catch (Exception e) {
            call.resolve();
        }
    }

    /** UMP consent (required for EEA users), then AdMob init + preloads.
     *  Ads must NEVER crash the game: every step is guarded. */
    private void requestConsentThenInit(Activity activity) {
        try {
            ConsentRequestParameters params = new ConsentRequestParameters.Builder().build();
            ConsentInformation consentInfo = UserMessagingPlatform.getConsentInformation(activity);
            consentInfo.requestConsentInfoUpdate(activity, params,
                    () -> {
                        try {
                            UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity,
                                    (ConsentForm.OnConsentFormDismissedListener) formError -> initAds(activity));
                        } catch (Exception e) {
                            initAds(activity);
                        }
                    },
                    requestError -> initAds(activity));
        } catch (Exception e) {
            initAds(activity);
        }
    }

    private void initAds(Activity activity) {
        try {
            MobileAds.initialize(activity, status -> {
                try {
                    loadRewarded();
                    loadInterstitial();
                    createBanner(activity);
                } catch (Exception ignored) {
                    // Ads unavailable — the game continues without them.
                }
            });
        } catch (Exception ignored) {
            // Ads unavailable — the game continues without them.
        }
    }

    private void loadRewarded() {
        Activity activity = getActivity();
        if (activity == null) return;
        try {
        RewardedAd.load(activity, REWARDED_UNIT_ID, new AdRequest.Builder().build(),
                new RewardedAdLoadCallback() {
                    @Override
                    public void onAdLoaded(RewardedAd ad) {
                        rewardedAd = ad;
                    }

                    @Override
                    public void onAdFailedToLoad(LoadAdError error) {
                        rewardedAd = null;
                    }
                });
        } catch (Exception ignored) {
            rewardedAd = null;
        }
    }

    private void loadInterstitial() {
        Activity activity = getActivity();
        if (activity == null) return;
        try {
        InterstitialAd.load(activity, INTERSTITIAL_UNIT_ID, new AdRequest.Builder().build(),
                new InterstitialAdLoadCallback() {
                    @Override
                    public void onAdLoaded(InterstitialAd ad) {
                        interstitialAd = ad;
                    }

                    @Override
                    public void onAdFailedToLoad(LoadAdError error) {
                        interstitialAd = null;
                    }
                });
        } catch (Exception ignored) {
            interstitialAd = null;
        }
    }

    private void createBanner(Activity activity) {
        if (bannerView != null) return;
        bannerView = new AdView(activity);
        bannerView.setAdUnitId(BANNER_UNIT_ID);
        bannerView.setAdSize(AdSize.BANNER);
        bannerView.setVisibility(View.GONE);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
        decor.addView(bannerView, lp);
        bannerView.loadAd(new AdRequest.Builder().build());
    }

    @PluginMethod
    public void showBanner(PluginCall call) {
        try {
            Activity activity = getActivity();
            if (activity != null) {
                activity.runOnUiThread(() -> {
                    try {
                        if (bannerView == null) createBanner(activity);
                        if (bannerView != null) bannerView.setVisibility(View.VISIBLE);
                    } catch (Exception ignored) {
                    }
                });
            }
        } catch (Exception ignored) {
        }
        call.resolve();
    }

    @PluginMethod
    public void hideBanner(PluginCall call) {
        try {
            Activity activity = getActivity();
            if (activity != null) {
                activity.runOnUiThread(() -> {
                    try {
                        if (bannerView != null) bannerView.setVisibility(View.GONE);
                    } catch (Exception ignored) {
                    }
                });
            }
        } catch (Exception ignored) {
        }
        call.resolve();
    }

    @PluginMethod
    public void showRewarded(PluginCall call) {
        Activity activity = getActivity();
        if (activity == null) {
            resolveUnavailable(call);
            return;
        }
        try {
        activity.runOnUiThread(() -> {
            if (rewardedAd == null) {
                // One retry: load, then show; if it still fails, report unavailable.
                RewardedAd.load(activity, REWARDED_UNIT_ID, new AdRequest.Builder().build(),
                        new RewardedAdLoadCallback() {
                            @Override
                            public void onAdLoaded(RewardedAd ad) {
                                rewardedAd = ad;
                                presentRewarded(activity, call);
                            }

                            @Override
                            public void onAdFailedToLoad(LoadAdError error) {
                                resolveUnavailable(call);
                            }
                        });
            } else {
                presentRewarded(activity, call);
            }
        });
        } catch (Exception e) {
            resolveUnavailable(call);
        }
    }

    private void presentRewarded(Activity activity, PluginCall call) {
        final boolean[] rewarded = {false};
        rewardedAd.setFullScreenContentCallback(new FullScreenContentCallback() {
            @Override
            public void onAdDismissedFullScreenContent() {
                rewardedAd = null;
                loadRewarded();
                JSObject result = new JSObject();
                result.put("rewarded", rewarded[0]);
                call.resolve(result);
            }

            @Override
            public void onAdFailedToShowFullScreenContent(AdError error) {
                rewardedAd = null;
                loadRewarded();
                resolveUnavailable(call);
            }
        });
        rewardedAd.show(activity, rewardItem -> rewarded[0] = true);
    }

    @PluginMethod
    public void showInterstitial(PluginCall call) {
        Activity activity = getActivity();
        if (activity == null || interstitialAd == null) {
            try { loadInterstitial(); } catch (Exception ignored) {}
            call.resolve();
            return;
        }
        try {
        activity.runOnUiThread(() -> {
            interstitialAd.setFullScreenContentCallback(new FullScreenContentCallback() {
                @Override
                public void onAdDismissedFullScreenContent() {
                    interstitialAd = null;
                    loadInterstitial();
                    call.resolve();
                }

                @Override
                public void onAdFailedToShowFullScreenContent(AdError error) {
                    interstitialAd = null;
                    loadInterstitial();
                    call.resolve();
                }
            });
            interstitialAd.show(activity);
        });
        } catch (Exception e) {
            call.resolve();
        }
    }

    private void resolveUnavailable(PluginCall call) {
        JSObject result = new JSObject();
        result.put("rewarded", false);
        result.put("unavailable", true);
        call.resolve(result);
    }
}
