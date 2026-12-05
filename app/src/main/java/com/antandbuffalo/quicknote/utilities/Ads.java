package com.antandbuffalo.quicknote.utilities;

import android.content.Context;
import android.view.View;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;

import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.MobileAds;
import com.google.android.ump.UserMessagingPlatform;

public final class Ads {
    private static final MutableLiveData<Boolean> initialized = new MutableLiveData<>();
    private static boolean initializationStarted;

    private Ads() {
    }

    @MainThread
    public static void initializeIfAllowed(Context context) {
        Context appContext = context.getApplicationContext();
        if (!UserMessagingPlatform.getConsentInformation(appContext).canRequestAds()) {
            return;
        }
        if (initializationStarted) {
            if (Boolean.TRUE.equals(initialized.getValue())) {
                initialized.setValue(true);
            }
            return;
        }

        initializationStarted = true;
        new Thread(() -> MobileAds.initialize(appContext, status -> initialized.postValue(true)),
                "MobileAdsInit").start();
    }

    @MainThread
    public static void bind(LifecycleOwner owner, AdView adView) {
        AdSize adSize = adView.getAdSize();
        int requiredWidth = adSize.getWidthInPixels(adView.getContext());
        int requiredHeight = adSize.getHeightInPixels(adView.getContext());
        adView.setVisibility(View.INVISIBLE);
        adView.addOnLayoutChangeListener((view, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) -> {
            boolean fits = right - left >= requiredWidth && bottom - top >= requiredHeight;
            view.setVisibility(fits ? View.VISIBLE : View.INVISIBLE);
        });

        owner.getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override
            public void onResume(@NonNull LifecycleOwner owner) {
                adView.resume();
            }

            @Override
            public void onPause(@NonNull LifecycleOwner owner) {
                adView.pause();
            }

            @Override
            public void onDestroy(@NonNull LifecycleOwner owner) {
                adView.destroy();
            }
        });

        initialized.observe(owner, new Observer<Boolean>() {
            @Override
            public void onChanged(Boolean ready) {
                if (Boolean.TRUE.equals(ready)
                        && UserMessagingPlatform.getConsentInformation(adView.getContext()).canRequestAds()) {
                    initialized.removeObserver(this);
                    adView.loadAd(new AdRequest.Builder().build());
                }
            }
        });
    }
}
