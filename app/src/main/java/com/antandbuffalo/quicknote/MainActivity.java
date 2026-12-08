package com.antandbuffalo.quicknote;

import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.AsyncTask;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

import com.antandbuffalo.quicknote.utilities.Ads;
import com.antandbuffalo.quicknote.service.ApiService;
import com.antandbuffalo.quicknote.service.DataHolder;
import com.antandbuffalo.quicknote.service.QuickNoteResponse;
import com.antandbuffalo.quicknote.utilities.Constants;
import com.antandbuffalo.quicknote.utilities.Theme;
import com.antandbuffalo.quicknote.utilities.Util;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.ump.ConsentInformation;
import com.google.android.ump.ConsentRequestParameters;
import com.google.android.ump.FormError;
import com.google.android.ump.UserMessagingPlatform;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import android.view.View;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.view.WindowCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.navigation.NavController;
import androidx.navigation.Navigation;
import androidx.navigation.ui.AppBarConfiguration;
import androidx.navigation.ui.NavigationUI;

import com.antandbuffalo.quicknote.databinding.ActivityMainBinding;

import android.view.Menu;
import android.view.MenuItem;

import java.io.IOException;

import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public class MainActivity extends AppCompatActivity {

    private AppBarConfiguration appBarConfiguration;
    private ActivityMainBinding binding;
    private ConsentInformation consentInformation;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        applyTheme();
        super.onCreate(savedInstanceState);

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        Util.applyWindowInsets(this, binding.getRoot(), true);
        consentInformation = UserMessagingPlatform.getConsentInformation(this);

        setSupportActionBar(binding.toolbar);

        NavController navController = Navigation.findNavController(this, R.id.nav_host_fragment_content_main);
        appBarConfiguration = new AppBarConfiguration.Builder(navController.getGraph()).build();
        NavigationUI.setupActionBarWithNavController(this, navController, appBarConfiguration);
        consentInformation.requestConsentInfoUpdate(this, new ConsentRequestParameters.Builder().build(),
                this::showConsentFormWhenResumed, this::onConsentFlowFinished);

//        binding.fab.setOnClickListener(new View.OnClickListener() {
//            @Override
//            public void onClick(View view) {
//                Snackbar.make(view, "Replace with your own action", Snackbar.LENGTH_LONG)
//                        .setAnchorView(R.id.fab)
//                        .setAction("Action", null).show();
//            }
//        });
//        DataHolder.getDataHolder(this);
    }

    private void showConsentFormWhenResumed() {
        if (getLifecycle().getCurrentState() == Lifecycle.State.DESTROYED) {
            return;
        }
        getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override
            public void onResume(@NonNull LifecycleOwner owner) {
                owner.getLifecycle().removeObserver(this);
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(
                        MainActivity.this, MainActivity.this::onConsentFlowFinished);
            }
        });
    }

    private void onConsentFlowFinished(FormError error) {
        if (error != null) {
            Log.w("QuickNoteAds", error.getMessage());
        }
        if (!isDestroyed()) {
            invalidateOptionsMenu();
        }
        Ads.initializeIfAllowed(this);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        // Inflate the menu; this adds items to the action bar if it is present.
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        menu.findItem(R.id.action_ad_privacy_options).setVisible(
                consentInformation.getPrivacyOptionsRequirementStatus()
                        == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED);
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        // Handle action bar item clicks here. The action bar will
        // automatically handle clicks on the Home/Up button, so long
        // as you specify a parent activity in AndroidManifest.xml.
        int id = item.getItemId();

        if (id == R.id.action_refresh) {
            Fragment navHostFragment = getSupportFragmentManager().findFragmentById(R.id.nav_host_fragment_content_main);
            if (navHostFragment != null) {
                Fragment currentFragment = navHostFragment.getChildFragmentManager().getPrimaryNavigationFragment();
                if (currentFragment instanceof FirstFragment) {
                    FirstFragment editor = (FirstFragment) currentFragment;
                    new MaterialAlertDialogBuilder(this)
                            .setTitle(R.string.replace_with_cloud_title)
                            .setMessage(R.string.replace_with_cloud_message)
                            .setNegativeButton(R.string.action_cancel, null)
                            .setPositiveButton(R.string.action_replace, (dialog, which) -> editor.refresh())
                            .show();
                }
            }
            return true;
        }
        if (id == R.id.action_share) {
            Fragment navHostFragment = getSupportFragmentManager().findFragmentById(R.id.nav_host_fragment_content_main);
            if (navHostFragment != null) {
                FirstFragment fragment = (FirstFragment) navHostFragment.getChildFragmentManager().getFragments().get(0);
                String text = fragment.getText();
                Intent sendIntent = new Intent();
                sendIntent.setAction(Intent.ACTION_SEND);
                sendIntent.putExtra(Intent.EXTRA_TEXT, text);
                sendIntent.setType("text/plain");

                Intent shareIntent = Intent.createChooser(sendIntent, null);
                startActivity(shareIntent);
            }
            return true;
        }
        if (id == R.id.action_clear) {
            Fragment navHostFragment = getSupportFragmentManager().findFragmentById(R.id.nav_host_fragment_content_main);
            if (navHostFragment != null) {
                Fragment currentFragment = navHostFragment.getChildFragmentManager().getPrimaryNavigationFragment();
                if (currentFragment instanceof FirstFragment) {
                    FirstFragment editor = (FirstFragment) currentFragment;
                    new MaterialAlertDialogBuilder(this)
                            .setTitle(R.string.clear_note_title)
                            .setMessage(R.string.clear_note_message)
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton(R.string.action_clear, (dialog, which) -> editor.clearText())
                            .show();
                }
            }
            return true;
        }
        if (id == R.id.action_privacy_policy) {
            Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://antandbuffalo.blogspot.com/2023/09/quick-note-privacy-policy.html"));
            startActivity(browserIntent);
            return true;
        }
        if (id == R.id.action_ad_privacy_options) {
            UserMessagingPlatform.showPrivacyOptionsForm(this, error -> {
                onConsentFlowFinished(error);
                if (error != null && !isDestroyed()) {
                    Toast.makeText(this, R.string.ad_privacy_options_error, Toast.LENGTH_SHORT).show();
                }
            });
            return true;
        }

        if (id == R.id.action_about) {
            Intent intent = new Intent(this, About.class);
            startActivity(intent);
            return true;
        }
        if (id == R.id.action_sync) {
            Intent intent = new Intent(this, SyncSetting.class);
            startActivity(intent);
            return true;
        }
        if (id == R.id.action_change_theme) {
            Theme[] themes = {Theme.DEFAULT, Theme.LIGHT, Theme.DARK};
            String currentTheme = Storage.getTheme(this);
            int selectedTheme = 0;
            for (int i = 0; i < themes.length; i++) {
                if (themes[i].getValue().equalsIgnoreCase(currentTheme)) {
                    selectedTheme = i;
                    break;
                }
            }
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.action_change_theme)
                    .setSingleChoiceItems(R.array.theme_options, selectedTheme, (dialog, which) -> {
                        Storage.setTheme(this, themes[which].getValue());
                        applyTheme();
                        dialog.dismiss();
                    })
                    .show();
            return true;
        }

        return super.onOptionsItemSelected(item);
    }

    @Override
    public boolean onSupportNavigateUp() {
        NavController navController = Navigation.findNavController(this, R.id.nav_host_fragment_content_main);
        return NavigationUI.navigateUp(navController, appBarConfiguration)
                || super.onSupportNavigateUp();
    }

    public void applyTheme() {
        if (Storage.getTheme(getApplicationContext()).equalsIgnoreCase(Theme.DEFAULT.getValue())) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        } else if (Storage.getTheme(getApplicationContext()).equalsIgnoreCase(Theme.LIGHT.getValue())) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
        } else {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        }
    }
}
