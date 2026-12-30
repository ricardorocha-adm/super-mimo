package com.supermimo.app;

import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

/**
 * Tela de Ajustes: chave da API, tipo de voz, perfil do usuario e memorias.
 */
public class SettingsActivity extends AppCompatActivity {

    private MemoryStore store;
    private EditText edtApiKey;
    private EditText edtProfile;
    private EditText edtMemory;
    private RadioGroup radioVoice;
    private TextView txtStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        store = new MemoryStore(this);

        edtApiKey = findViewById(R.id.edtApiKey);
        edtProfile = findViewById(R.id.edtProfile);
        edtMemory = findViewById(R.id.edtMemory);
        radioVoice = findViewById(R.id.radioVoice);
        txtStatus = findViewById(R.id.txtStatus);
        Button btnSave = findViewById(R.id.btnSave);

        // Carrega valores atuais
        edtApiKey.setText(store.getApiKey());
        edtProfile.setText(store.getProfile());
        edtMemory.setText(store.getMemory());

        if ("google".equals(store.getVoiceMode())) {
            radioVoice.check(R.id.radioVoiceGoogle);
        } else {
            radioVoice.check(R.id.radioVoiceMimo);
        }

        btnSave.setOnClickListener(v -> {
            String key = edtApiKey.getText().toString().trim();
            String profile = edtProfile.getText().toString().trim();
            String memory = edtMemory.getText().toString().trim();

            if (key.isEmpty()) {
                Toast.makeText(this, "Cole sua chave da API primeiro 🔑", Toast.LENGTH_SHORT).show();
                return;
            }

            store.setApiKey(key);
            store.setProfile(profile);
            store.setMemory(memory);

            int selected = radioVoice.getCheckedRadioButtonId();
            if (selected == R.id.radioVoiceGoogle) {
                store.setVoiceMode("google");
            } else {
                store.setVoiceMode("mimo");
            }

            txtStatus.setText("Tudo salvo! O Mimo já te conhece melhor. 💙");
            Toast.makeText(this, "Ajustes salvos ✅", Toast.LENGTH_SHORT).show();
        });
    }
}
