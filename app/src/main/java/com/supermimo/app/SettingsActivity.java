package com.supermimo.app;

import android.media.MediaPlayer;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.view.View;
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
 * Ajustes do Super MiMo: chaves de API, vozes, perfil e memorias.
 * Tela de configuracao, limpa e direta. O controle do Radar MiMo
 * fica no painel inicial e na conversa, onde ele faz sentido.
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

        carregarValores();
        criarVozLocal();

        // O status so aparece quando ha algo a dizer.
        ocultarStatus();

        btnSave.setOnClickListener(v -> salvarAjustes());
        btnTestVoice.setOnClickListener(v -> testSelectedVoice());
    }

    private void carregarValores() {
        edtApiKey.setText(store.getApiKey());
        edtGoogleCloudKey.setText(store.getGoogleCloudKey());
        edtProfile.setText(store.getProfile());
        edtMemory.setText(store.getMemory());

        String modo = store.getVoiceMode();

        if ("google".equals(modo)) {
            radioVoice.check(R.id.radioVoiceGoogle);
        } else if ("mimo".equals(modo)) {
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
    }

    private void criarVozLocal() {
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int resultado = tts.setLanguage(new Locale("pt", "BR"));
                ttsReady = resultado != TextToSpeech.LANG_MISSING_DATA
                        && resultado != TextToSpeech.LANG_NOT_SUPPORTED;
            }
        });
    }

    // ==================== STATUS ====================

    /** Mostra uma mensagem curta no fim da tela. */
    private void mostrarStatus(String mensagem) {
        if (txtStatus == null) {
            return;
        }
        if (mensagem == null || mensagem.trim().isEmpty()) {
            ocultarStatus();
            return;
        }
        txtStatus.setText(mensagem);
        txtStatus.setVisibility(View.VISIBLE);
    }

    /** Esconde o texto de status quando nao ha nada a informar. */
    private void ocultarStatus() {
        if (txtStatus == null) {
            return;
        }
        txtStatus.setText("");
        txtStatus.setVisibility(View.GONE);
    }

    // ==================== SALVAR ====================

    private void salvarAjustes() {
        String key = edtApiKey.getText().toString().trim();
        String googleKey = edtGoogleCloudKey.getText().toString().trim();
        String profile = edtProfile.getText().toString().trim();
        String memory = edtMemory.getText().toString().trim();

        if (key.isEmpty()) {
            mostrarStatus("Cole sua chave da API MiMo primeiro.");
            Toast.makeText(this, "Cole sua chave da API MiMo primeiro.", Toast.LENGTH_SHORT).show();
            return;
        }

        store.setApiKey(key);
        store.setGoogleCloudKey(googleKey);
        store.setProfile(profile);
        store.setMemory(memory);

        int selecionado = radioVoice.getCheckedRadioButtonId();

        if (selecionado == R.id.radioVoiceGoogle) {
            store.setVoiceMode("google");
        } else if (selecionado == R.id.radioVoiceMimo) {
            store.setVoiceMode("mimo");
        } else {
            store.setVoiceMode("gcloud");
        }

        int googleVoice = radioGcloudVoice.getCheckedRadioButtonId();

        if (googleVoice == R.id.radioGcloudWavenetB) {
            store.setGoogleCloudVoice("pt-BR-Wavenet-B");
        } else {
            store.setGoogleCloudVoice("pt-BR-Neural2-B");
        }

        int voiceId = radioVoiceId.getCheckedRadioButtonId();

        if (voiceId == R.id.radioVoiceDean) {
            store.setVoiceId("Dean");
        } else {
            store.setVoiceId("Milo");
        }

        store.setGoogleMaleVoice(checkGoogleMale.isChecked());

        mostrarStatus("Ajustes salvos. O MiMo já te conhece melhor.");
        Toast.makeText(this, "Ajustes salvos", Toast.LENGTH_SHORT).show();
    }

    // ==================== TESTE DE VOZ ====================

    private void testSelectedVoice() {
        String frase = "Olá, Ricardo! Eu sou o MiMo. Essa é a minha voz.";
        String limpa = frase.replaceAll("[*_#`]", "");

        int selecionado = radioVoice.getCheckedRadioButtonId();

        if (selecionado == R.id.radioVoiceGcloud) {
            testarGoogleCloud(limpa);
        } else if (selecionado == R.id.radioVoiceMimo) {
            testarVozMimo(limpa);
        } else {
            testarVozLocal(frase);
        }
    }

    private void testarGoogleCloud(String texto) {
        String key = edtGoogleCloudKey.getText().toString().trim();

        if (key.isEmpty()) {
            mostrarStatus("Cole a chave do Google Cloud no campo acima primeiro.");
            return;
        }

        String voz = radioGcloudVoice.getCheckedRadioButtonId() == R.id.radioGcloudWavenetB
                ? "pt-BR-Wavenet-B"
                : "pt-BR-Neural2-B";

        mostrarStatus("Testando a voz masculina natural (" + voz + ")…");

        new GoogleCloudVoiceApi().synthesize(
                key,
                texto,
                voz,
                new GoogleCloudVoiceApi.VoiceListener() {
                    @Override
                    public void onSuccess(byte[] audioBytes) {
                        runOnUiThread(() -> {
                            playAudioBytes(audioBytes, "mp3");
                            mostrarStatus("Voz masculina natural funcionando (" + voz + ").");
                        });
                    }

                    @Override
                    public void onError(String error) {
                        runOnUiThread(() -> mostrarStatus(error));
                    }
                }
        );
    }

    private void testarVozMimo(String texto) {
        String key = edtApiKey.getText().toString().trim();

        if (key.isEmpty()) {
            mostrarStatus("Cole a chave da API MiMo no campo acima primeiro.");
            return;
        }

        String voz = radioVoiceId.getCheckedRadioButtonId() == R.id.radioVoiceDean
                ? "Dean"
                : "Milo";

        mostrarStatus("Testando a voz do MiMo (" + voz + ")…");

        new MiMoVoiceApi().synthesize(
                key,
                texto,
                voz,
                new MiMoVoiceApi.VoiceListener() {
                    @Override
                    public void onSuccess(byte[] audioBytes) {
                        runOnUiThread(() -> {
                            playAudioBytes(audioBytes, "wav");
                            mostrarStatus("Voz do MiMo funcionando (" + voz + ").");
                        });
                    }

                    @Override
                    public void onError(String error) {
                        runOnUiThread(() -> mostrarStatus(error));
                    }
                }
        );
    }

    private void testarVozLocal(String frase) {
        if (!ttsReady || tts == null) {
            mostrarStatus("Voz local do Google não disponível neste aparelho.");
            return;
        }

        tts.setPitch(checkGoogleMale.isChecked() ? 0.85f : 1.0f);
        tts.setSpeechRate(1.0f);
        tts.speak(frase, TextToSpeech.QUEUE_FLUSH, null, "teste_voz");

        mostrarStatus("Voz local do Google funcionando"
                + (checkGoogleMale.isChecked() ? " (tom mais grave)." : "."));
    }

    private void playAudioBytes(byte[] audioBytes, String extensao) {
        try {
            if (mediaPlayer != null) {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
                mediaPlayer.release();
                mediaPlayer = null;
            }

            File arquivo = new File(getCacheDir(), "teste_voz." + extensao);
            FileOutputStream stream = new FileOutputStream(arquivo);
            stream.write(audioBytes);
            stream.close();

            mediaPlayer = new MediaPlayer();
            mediaPlayer.setDataSource(arquivo.getAbsolutePath());
            mediaPlayer.prepare();
            mediaPlayer.start();
        } catch (Exception e) {
            mostrarStatus("Não consegui tocar o áudio: " + e.getMessage());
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
