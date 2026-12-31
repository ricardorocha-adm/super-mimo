package com.supermimo.app;

import android.os.Bundle;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

/**
 * Tela de Ajustes: chave da API, tipo de voz, voz masculina,
 * perfil do usuario e memorias.
 */
public class SettingsActivity extends AppCompatActivity {

    private MemoryStore store;
    private EditText edtApiKey;
    private EditText edtProfile;
    private EditText edtMemory;
    private RadioGroup radioVoice;
    private RadioGroup radioVoiceId;
    private CheckBox checkGoogleMale;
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
        radioVoiceId = findViewById(R.id.radioVoiceId);
        checkGoogleMale = findViewById(R.id.checkGoogleMale);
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

        if ("Dean".equals(store.getVoiceId())) {
            radioVoiceId.check(R.id.radioVoiceDean);
        } else {
            radioVoiceId.check(R.id.radioVoiceMilo);
        }

        checkGoogleMale.setChecked(store.isGoogleMaleVoice());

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

            int selectedId = radioVoiceId.getCheckedRadioButtonId();
            if (selectedId == R.id.radioVoiceDean) {
                store.setVoiceId("Dean");
            } else {
                store.setVoiceId("Milo");
            }

            store.setGoogleMaleVoice(checkGoogleMale.isChecked());

            txtStatus.setText("Tudo salvo! O Mimo já te conhece melhor. 💙");
            Toast.makeText(this, "Ajustes salvos ✅", Toast.LENGTH_SHORT).show();
        });
    }
}
