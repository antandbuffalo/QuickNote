package com.antandbuffalo.quicknote.utilities;

import android.content.ContentResolver;
import android.content.Context;
import android.os.Build;
import android.provider.Settings;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.antandbuffalo.quicknote.Storage;
import com.antandbuffalo.quicknote.service.DataHolder;
import com.antandbuffalo.quicknote.service.QuickNoteModel;
import com.antandbuffalo.quicknote.service.QuickNoteResponse;

import java.util.UUID;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class Util {
    public static String getUniqueId(ContentResolver contentResolver, Context context) {
        String uniqueIdFromStorage = Storage.getString(context, Constants.STORAGE_KEY_UNIQUE_ID, null);
        if (uniqueIdFromStorage != null) {
            return uniqueIdFromStorage;
        }
        String androidId = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID);
        if (androidId != null) {
            Storage.putString(context, Constants.STORAGE_KEY_UNIQUE_ID, androidId);
            return androidId;
        }
        String uniqueID = UUID.randomUUID().toString();
        Storage.putString(context, Constants.STORAGE_KEY_UNIQUE_ID, uniqueID);
        return uniqueID;
    }

    public static void sendData(ContentResolver contentResolver, Context context) {
        QuickNoteModel quickNoteModel = new QuickNoteModel();
        quickNoteModel.id = Util.getUniqueId(contentResolver, context);
        quickNoteModel.text = Storage.getString(context, Constants.STORAGE_KEY_TEXT, "");
        Call<QuickNoteResponse> call = DataHolder.getDataHolder(context).apiService.sendNote(quickNoteModel);
        call.enqueue(new Callback<QuickNoteResponse>() {
            @Override
            public void onResponse(Call<QuickNoteResponse> call, Response<QuickNoteResponse> response) {
                if (response.isSuccessful()) {
                    // Use response.body() to get the created user.
                    System.out.println("success api call");
                } else {
                    // Handle the error.
                }
            }

            @Override
            public void onFailure(Call<QuickNoteResponse> call, Throwable t) {
                // Handle the failure.
                System.out.println("failure api call" + t);
            }
        });
    }

    public static void applyWindowInsets(AppCompatActivity activity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return;
        }

        applyWindowInsets(activity, activity.findViewById(android.R.id.content), false);
    }

    public static void applyWindowInsets(AppCompatActivity activity, View content,
            boolean dispatchToChildren) {
        WindowCompat.setDecorFitsSystemWindows(activity.getWindow(), false);
        ViewCompat.setOnApplyWindowInsetsListener(content, (view, windowInsets) -> {
            Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(insets.left, insets.top, insets.right, insets.bottom);
            return dispatchToChildren ? windowInsets : WindowInsetsCompat.CONSUMED;
        });
        ViewCompat.requestApplyInsets(content);
    }

    public static boolean changeTheme(Context context) {
        String theme = Storage.getTheme(context);
        if (theme.equalsIgnoreCase(Theme.DARK.getValue())) {
            Storage.setTheme(context, Theme.LIGHT.getValue());
        } else {
            Storage.setTheme(context, Theme.DARK.getValue());
        }
        return true;
    }
}
