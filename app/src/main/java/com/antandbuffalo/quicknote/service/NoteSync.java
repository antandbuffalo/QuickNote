package com.antandbuffalo.quicknote.service;

import android.content.Context;

import androidx.annotation.MainThread;
import androidx.annotation.StringRes;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.antandbuffalo.quicknote.R;
import com.antandbuffalo.quicknote.Storage;
import com.antandbuffalo.quicknote.utilities.Constants;
import com.antandbuffalo.quicknote.utilities.Debouncer;
import com.antandbuffalo.quicknote.utilities.Util;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

@MainThread
public final class NoteSync {
    public static final int NO_STATUS = 0;
    private static final long EDIT_SYNC_DELAY_MS = 2000;
    private static final long CONFIRMATION_DURATION_MS = 2500;
    private static NoteSync instance;

    private final Context context;
    private final Debouncer debouncer = new Debouncer();
    private final MutableLiveData<Integer> status = new MutableLiveData<>(NO_STATUS);
    private long revision;
    private boolean uploadReady;
    private boolean uploadInProgress;

    private NoteSync(Context context) {
        this.context = context.getApplicationContext();
    }

    public static NoteSync getInstance(Context context) {
        if (instance == null) {
            instance = new NoteSync(context);
        }
        return instance;
    }

    public LiveData<Integer> getStatus() {
        return status;
    }

    public void saveEdit(String text) {
        boolean saved = Storage.putString(context, Constants.STORAGE_KEY_TEXT, text);
        boolean autoSync = Storage.getBoolean(context, Constants.STORAGE_KEY_AUTO_SYNC, false);
        if (saved && autoSync) {
            scheduleUpload(EDIT_SYNC_DELAY_MS);
        } else {
            invalidatePendingUpload();
            setStatus(saved ? R.string.note_saved_locally : R.string.note_save_failed);
        }
    }

    public void setAutoSyncEnabled(boolean enabled) {
        Storage.putBoolean(context, Constants.STORAGE_KEY_AUTO_SYNC, enabled);
        if (status.getValue() == R.string.note_save_failed) {
            return;
        }
        if (enabled) {
            scheduleUpload(0);
        } else {
            invalidatePendingUpload();
            setStatus(NO_STATUS);
        }
    }

    public boolean savePairedNote(String deviceId, String text) {
        invalidatePendingUpload();
        boolean saved = Storage.getSharedPreference(context).edit()
                .putString(Constants.STORAGE_KEY_UNIQUE_ID, deviceId)
                .putString(Constants.STORAGE_KEY_TEXT, text)
                .commit();
        setStatus(saved ? R.string.note_saved_locally : R.string.note_save_failed);
        return saved;
    }

    private void scheduleUpload(long delayMs) {
        invalidatePendingUpload();
        long scheduledRevision = revision;
        setStatus(R.string.note_syncing);
        debouncer.debounce("upload", () -> {
            if (scheduledRevision == revision) {
                uploadReady = true;
                uploadIfReady();
            }
        }, delayMs);
    }

    private void invalidatePendingUpload() {
        revision++;
        uploadReady = false;
    }

    private void uploadIfReady() {
        // Serialize requests so a newer edit waits for the current upload to finish.
        if (!uploadReady || uploadInProgress) {
            return;
        }
        uploadReady = false;
        uploadInProgress = true;
        long uploadedRevision = revision;

        QuickNoteModel note = new QuickNoteModel();
        note.id = Util.getUniqueId(context.getContentResolver(), context);
        note.text = Storage.getString(context, Constants.STORAGE_KEY_TEXT, "");
        DataHolder.getDataHolder(context).apiService.sendNote(note).enqueue(new Callback<QuickNoteResponse>() {
            @Override
            public void onResponse(Call<QuickNoteResponse> call, Response<QuickNoteResponse> response) {
                finishUpload(uploadedRevision, response.isSuccessful());
            }

            @Override
            public void onFailure(Call<QuickNoteResponse> call, Throwable error) {
                finishUpload(uploadedRevision, false);
            }
        });
    }

    private void finishUpload(long uploadedRevision, boolean succeeded) {
        uploadInProgress = false;
        if (uploadedRevision == revision) {
            setStatus(succeeded ? R.string.note_synced : R.string.note_sync_failed);
        }
        uploadIfReady();
    }

    private void setStatus(@StringRes int message) {
        if (status.getValue() != message) {
            status.setValue(message);
        }
        if (message == R.string.note_saved_locally || message == R.string.note_synced) {
            debouncer.debounce("confirmation", () -> {
                if (status.getValue() == message) {
                    status.setValue(NO_STATUS);
                }
            }, CONFIRMATION_DURATION_MS);
        }
    }
}
