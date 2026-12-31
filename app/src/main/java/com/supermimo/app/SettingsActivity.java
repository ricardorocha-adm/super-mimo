package com.supermimo.app;

import android.media.MediaPlayer;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.util.Base64;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Locale;

/**
 * Tela de Ajustes: chaves de API (MiMo e Google Cloud), vozes,
 * teste de voz com diagnostico, perfil do usuario e memorias.
 */
public class SettingsActivity extends AppCompatActivity {

    private MemoryStore store;
    private EditText edtApiKey;
    private EditText edtGoogleCloudKey;
    private EditText edtProfile;
    private EditText edtMemory;
    private RadioGroup radioVoice;
    private RadioGroup radioGcloudVoice;
    private RadioGroup radioVoiceId;
    private CheckBox checkGoogleMale;
    private TextView txtStatus;
    private MediaPlayer mediaPlayer;
    private TextToSpeech tts;
    private boolean ttsReady = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        store = new MemoryStore(this);

        edtApiKey = findViewById(R.id.edtApiKey);
        edtGoogleCloudKey = findViewById(R.id.edtGoogleCloudKey);
        edtProfile = findViewById(R.id.edtProfile);
        edtMemory = findViewById(R.id.edtMemory);
        radioVoice = findViewById(R.id.radioVoice);
        radioGcloudVoice = findViewById(R.id.radioGcloudVoice);
        radioVoiceId = findViewById(R.id.radioVoiceId);
        checkGoogleMale = findViewById(R.id.checkGoogleMale);
        txtStatus = findViewById(R.id.txtStatus);
        Button btnSave = findViewById(R.id.btnSave);
        Button btnTestVoice = findViewById(R.id.btnTestVoice);

        // Carrega valores atuais
        edtApiKey.setText(store.getApiKey());
        edtGoogleCloudKey.setText(store.getGoogleCloudKey());
        edtProfile.setText(store.getProfile());
        edtMemory.setText(store.getMemory());

        String mode = store.getVoiceMode();
        if ("google".equals(mode)) {
            radioVoice.check(R.id.radioVoiceGoogle);
        } else if ("mimo".equals(mode)) {
            radioVoice.check(R.id.radioVoiceMimo);
        } else {
            radioVoice.check(R.id.radioVoiceGcloud);
        }

        if ("pt-BR-Wavenet-B".equals(store.getGoogleCloudVoice())) {
            radioGcloudVoice.check(R.id.radioGcloudWavenetB);
        } else {
            radioGcloudVoice.check(R.id.radioGcloudNeural2B);
        }

        if ("Dean".equals(store.getVoiceId())) {
            radioVoiceId.check(R.id.radioVoiceDean);
        } else {
            radioVoiceId.check(R.id.radioVoiceMilo);
        }

        checkGoogleMale.setChecked(store.isGoogleMaleVoice());

        // Voz local para testes
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int result = tts.setLanguage(new Locale("pt", "BR"));
                ttsReady = (result != TextToSpeech.LANG_MISSING_DATA
                        && result != TextToSpeech.LANG_NOT_SUPPORTED);
            }
        });

        // ---------- Salvar ----------
        btnSave.setOnClickListener(v -> {
            String key = edtApiKey.getText().toString().trim();
            String gcloudKey = edtGoogleCloudKey.getText().toString().trim();
            String profile = edtProfile.getText().toString().trim();
            String memory = edtMemory.getText().toString().trim();

            if (key.isEmpty()) {
                Toast.makeText(this, "Cole sua chave da API MiMo primeiro 🔑", Toast.LENGTH_SHORT).show();
                return;
            }

            store.setApiKey(key);
            store.setGoogleCloudKey(gcloudKey);
            store.setProfile(profile);
            store.setMemory(memory);

            int selected = radioVoice.getCheckedRadioButtonId();
            if (selected == R.id.radioVoiceGoogle) {
                store.setVoiceMode("google");
            } else if (selected == R.id.radioVoiceMimo) {
                store.setVoiceMode("mimo");
            } else {
                store.setVoiceMode("gcloud");
            }

            int selectedGcloud = radioGcloudVoice.getCheckedRadioButtonId();
            if (selectedGcloud == R.id.radioGcloudWavenetB) {
                store.setGoogleCloudVoice("pt-BR-Wavenet-B");
            } else {
                store.setGoogleCloudVoice("pt-BR-Neural2-B");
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

        // ---------- Testar voz ----------
        btnTestVoice.setOnClickListener(v -> testSelectedVoice());
    }

    private void testSelectedVoice() {
        String phrase = "Olá, Ricardo! Eu sou o Mimo. Essa é a minha voz.";
        String clean = phrase.replaceAll("[*_#`]", "");

        int selected = radioVoice.getCheckedRadioButtonId();

        if (selected == R.id.radioVoiceGcloud) {
            String key = edtGoogleCloudKey.getText().toString().trim();
            if (key.isEmpty()) {
                txtStatus.setText("❌ Cole a chave do Google Cloud no campo acima primeiro.");
                return;
            }
            String voiceName = radioGcloudVoice.getCheckedRadioButtonId() == R.id.radioGcloudWavenetB
                    ? "pt-BR-Wavenet-B" : "pt-BR-Neural2-B";

            txtStatus.setText("🎧 Testando a voz masculina natural (" + voiceName + ")...");
            new GoogleCloudVoiceApi().synthesize(key, clean, voiceName, new GoogleCloudVoiceApi.VoiceListener() {
                @Override
                public void onSuccess(byte[] audioBytes) {
                    runOnUiThread(() -> {
                        playAudioBytes(audioBytes, "mp3");
                        txtStatus.setText("✅ Voz masculina natural funcionando! (" + voiceName + ")");
                    });
                }

                @Override
                public void onError(String error) {
                    runOnUiThread(() -> txtStatus.setText("❌ " + error));
                }
            });

        } else if (selected == R.id.radioVoiceMimo) {
            String key = edtApiKey.getText().toString().trim();
            if (key.isEmpty()) {
                txtStatus.setText("❌ Cole a chave da API MiMo no campo acima primeiro.");
                return;
            }
            String voiceId = radioVoiceId.getCheckedRadioButtonId() == R.id.radioVoiceDean ? "Dean" : "Milo";

            txtStatus.setText("🎧 Testando a voz do MiMo (" + voiceId + ")...");
            new MiMoVoiceApi().synthesize(key, clean, voiceId, new MiMoVoiceApi.VoiceListener() {
                @Override
                public void onSuccess(byte[] audioBytes) {
                    runOnUiThread(() -> {
                        playAudioBytes(audioBytes, "wav");
                        txtStatus.setText("✅ Voz do MiMo funcionando! (" + voiceId + ")");
                    });
                }

                @Override
                public void onError(String error) {
                    runOnUiThread(() -> txtStatus.setText("❌ " + error));
                }
            });

        } else {
            // Voz local do Google
            if (ttsReady && tts != null) {
                if (checkGoogleMale.isChecked()) {
                    tts.setPitch(0.85f);
                } else {
                    tts.setPitch(1.0f);
                }
                tts.setSpeechRate(1.0f);
                tts.speak(phrase, TextToSpeech.QUEUE_FLUSH, null, "teste_voz");
                txtStatus.setText("✅ Voz local do Google funcionando!" +
                        (checkGoogleMale.isChecked() ? " (tom mais grave)" : ""));
            } else {
                txtStatus.setText("❌ Voz local do Google não disponível neste aparelho.");
            }
        }
    }

    private void playAudioBytes(byte[] audioBytes, String extension) {
        try {
            if (mediaPlayer != null) {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
                mediaPlayer.release();
                mediaPlayer = null;
            }

            File temp = new File(getCacheDir(), "teste_voz." + extension);
            FileOutputStream fos = new FileOutputStream(temp);
            fos.write(audioBytes);
            fos.close();

            mediaPlayer = new MediaPlayer();
            mediaPlayer.setDataSource(temp.getAbsolutePath());
            mediaPlayer.prepare();
            mediaPlayer.start();
        } catch (Exception e) {
            txtStatus.setText("❌ Não consegui tocar o áudio: " + e.getMessage());
        }
    }

    @Override
    protected void onDestroy() {
        if (mediaPlayer != null) {
            mediaPlayer.release();
            mediaPlayer = null;
        }
        if (tts != null) {
            tts.shutdown();
        }
        super.onDestroy();
    }
}
