package com.supermimo.app;

import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

/**
 * Tela de Ajustes: chave da API, perfil e memorias.
 * Tudo salvo apenas no celular.
 */
public class SettingsActivity extends AppCompatActivity {

    private MemoryStore store;
    private EditText edtApiKey;
    private EditText edtProfile;
    private EditText edtMemory;
    private TextView txtStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        store = new MemoryStore(this);

        edtApiKey = findViewById(R.id.edtApiKey);
        edtProfile = findViewById(R.id.edtProfile);
        edtMemory = findViewById(R.id.edtMemory);
        txtStatus = findViewById(R.id.txtStatus);
        Button btnSave = findViewById(R.id.btnSave);

        // Carrega o que ja estiver salvo
        edtApiKey.setText(store.getApiKey());
        edtProfile.setText(store.getProfile());
        edtMemory.setText(store.getMemory());

        // Botao salvar
        btnSave.setOnClickListener(v -> {
            String key = edtApiKey.getText().toString().trim();

            if (key.isEmpty()) {
                txtStatus.setText("⚠️ Cole sua chave da API MiMo para conversar");
                txtStatus.setTextColor(getColor(R.color.mimo_orange));
                return;
            }

            if (!key.startsWith("sk-")) {
                txtStatus.setText("⚠️ A chave MiMo comeca com sk- — confira e cole novamente");
                txtStatus.setTextColor(getColor(R.color.mimo_orange));
                return;
            }

            store.setApiKey(key);
            store.setProfile(edtProfile.getText().toString());
            store.setMemory(edtMemory.getText().toString());

            txtStatus.setText("✅ Tudo salvo! O Super MiMo ja te conhece melhor.");
            txtStatus.setTextColor(getColor(R.color.mimo_orange));
            Toast.makeText(this, "Ajustes salvos 💙", Toast.LENGTH_SHORT).show();
        });
    }
}
