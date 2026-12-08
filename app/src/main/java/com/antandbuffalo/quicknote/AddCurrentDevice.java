package com.antandbuffalo.quicknote;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import com.antandbuffalo.quicknote.service.DataHolder;
import com.antandbuffalo.quicknote.service.NoteSync;
import com.antandbuffalo.quicknote.service.QuickNoteModel;
import com.antandbuffalo.quicknote.service.QuickNoteResponse;
import com.antandbuffalo.quicknote.utilities.Ads;
import com.antandbuffalo.quicknote.utilities.Util;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AddCurrentDevice extends AppCompatActivity {
    EditText passcodeField;
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_current_device);
        Util.applyWindowInsets(this);

        Toolbar toolbar = (Toolbar) findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        getSupportActionBar().setDisplayShowHomeEnabled(true);

        passcodeField = findViewById(R.id.passcodeField);
        Button addButton = findViewById(R.id.addButton);
        addButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                validatePasscode();
            }
        });

        Ads.bind(this, findViewById(R.id.adView4));
    }

    public void validatePasscode() {
        String passcode = passcodeField.getText().toString().trim();
        if(passcode.equalsIgnoreCase("")) {
            return;
        }
        QuickNoteModel quickNoteModel = new QuickNoteModel();
        quickNoteModel.passcode = passcode;
        Call<QuickNoteResponse> call = DataHolder.getDataHolder(this).apiService.validatePasscode(quickNoteModel);
        call.enqueue(new Callback<QuickNoteResponse>() {
            @Override
            public void onResponse(Call<QuickNoteResponse> call, Response<QuickNoteResponse> response) {
                QuickNoteResponse pairedNote = response.body();
                if (!response.isSuccessful() || pairedNote == null || pairedNote.getId() == null) {
                    Toast.makeText(AddCurrentDevice.this, "Error validating Passcode. Please try again", Toast.LENGTH_LONG).show();
                    return;
                }
                if (!NoteSync.getInstance(AddCurrentDevice.this).savePairedNote(pairedNote.getId(), pairedNote.getText())) {
                    Toast.makeText(AddCurrentDevice.this, R.string.note_save_failed, Toast.LENGTH_LONG).show();
                    return;
                }
                Toast.makeText(AddCurrentDevice.this, "Device added successfully", Toast.LENGTH_SHORT).show();
                finish();
            }

            @Override
            public void onFailure(Call<QuickNoteResponse> call, Throwable t) {
                // Handle the failure.
                System.out.println("failure api call" + t);
            }
        });
    }

    @Override
    public boolean onSupportNavigateUp() {
        onBackPressed();
        return true;
    }
}
