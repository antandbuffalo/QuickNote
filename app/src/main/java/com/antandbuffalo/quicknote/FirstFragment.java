package com.antandbuffalo.quicknote;

import android.content.Context;
import android.os.AsyncTask;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import com.antandbuffalo.quicknote.databinding.FragmentFirstBinding;
import com.antandbuffalo.quicknote.service.DataHolder;
import com.antandbuffalo.quicknote.service.NoteSync;
import com.antandbuffalo.quicknote.service.QuickNoteResponse;
import com.antandbuffalo.quicknote.utilities.Ads;
import com.antandbuffalo.quicknote.utilities.Constants;
import com.antandbuffalo.quicknote.utilities.Util;

import java.io.IOException;

import retrofit2.Response;

public class FirstFragment extends Fragment {

    private FragmentFirstBinding binding;
    private NoteSync noteSync;
    private final TextWatcher noteWatcher = new TextWatcher() {
        @Override
        public void beforeTextChanged(CharSequence text, int start, int count, int after) {
        }

        @Override
        public void onTextChanged(CharSequence text, int start, int before, int count) {
        }

        @Override
        public void afterTextChanged(Editable editable) {
            noteSync.saveEdit(editable.toString());
        }
    };

    @Override
    public View onCreateView(
            LayoutInflater inflater, ViewGroup container,
            Bundle savedInstanceState
    ) {
        binding = FragmentFirstBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    public void refresh() {
        new FetchData().execute();
    }

    public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Ads.bind(getViewLifecycleOwner(), binding.adView);
        View adContainer = binding.adContainer;
        ViewCompat.setOnApplyWindowInsetsListener(view, (editorView, insets) -> {
            boolean keyboardVisible = insets.isVisible(WindowInsetsCompat.Type.ime());
            adContainer.setVisibility(keyboardVisible ? View.GONE : View.VISIBLE);
            return insets;
        });
        ViewCompat.requestApplyInsets(view);
        noteSync = NoteSync.getInstance(requireContext());
        noteSync.getStatus().observe(getViewLifecycleOwner(), message -> {
            boolean showStatus = message != NoteSync.NO_STATUS;
            binding.noteStatus.setVisibility(showStatus ? View.VISIBLE : View.INVISIBLE);
            if (showStatus) {
                binding.noteStatus.setText(message);
            }
        });
        binding.editTextTextMultiLine.setText(
                Storage.getString(requireContext(), Constants.STORAGE_KEY_TEXT, ""));
    }

    @Override
    public void onViewStateRestored(Bundle savedInstanceState) {
        super.onViewStateRestored(savedInstanceState);
        binding.editTextTextMultiLine.addTextChangedListener(noteWatcher);
    }

    public String getText() {
        return binding.editTextTextMultiLine.getText().toString();
    }

    public void clearText() {
        binding.editTextTextMultiLine.setText("");
    }

    @Override
    public void onDestroyView() {
        binding.editTextTextMultiLine.removeTextChangedListener(noteWatcher);
        super.onDestroyView();
        binding = null;
    }

    @Override
    public void onResume() {
        super.onResume();
        // Pairing can replace the locally saved note while the editor is in the background.
        String savedText = Storage.getString(requireContext(), Constants.STORAGE_KEY_TEXT, "");
        if (noteSync.getStatus().getValue() != R.string.note_save_failed && !getText().equals(savedText)) {
            binding.editTextTextMultiLine.removeTextChangedListener(noteWatcher);
            binding.editTextTextMultiLine.setText(savedText);
            binding.editTextTextMultiLine.addTextChangedListener(noteWatcher);
        }
    }

    public class FetchData extends AsyncTask<Void, Void, QuickNoteResponse> {
        private final Context appContext = requireContext().getApplicationContext();

        @Override
        protected QuickNoteResponse doInBackground(Void... voids) {
            DataHolder dataHolder = DataHolder.getDataHolder(appContext);
            try {
                String noteId = Util.getUniqueId(appContext.getContentResolver(), appContext);
                Response<QuickNoteResponse> response = dataHolder.apiService.getNote(noteId).execute();
                if (response.isSuccessful()) {
                    return response.body();
                }
            } catch (IOException e) {
                e.printStackTrace();
            }
            return null;
        }

        @Override
        protected void onPostExecute(QuickNoteResponse data) {
            if (binding == null || !isAdded()) {
                return;
            }
            if (data == null) {
                Toast.makeText(appContext, R.string.cloud_fetch_failed, Toast.LENGTH_SHORT).show();
                return;
            }
            String cloudText = data.getText();
            if (cloudText == null || cloudText.trim().isEmpty()) {
                Toast.makeText(appContext, R.string.cloud_note_empty, Toast.LENGTH_SHORT).show();
                return;
            }
            binding.editTextTextMultiLine.setText(cloudText);
        }
    }
}
