package com.supermimo.app;

import android.media.MediaPlayer;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Locale;

/**
 * Tela de Ajustes: chaves de API (MiMo e Google Cloud), vozes,
 * teste de voz com diagnostico, perfil do usuario, memorias
 * e controle do Radar MiMo, incluindo as notificacoes do sistema.
 * Todos os avisos usam texto limpo, sem emojis.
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

        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int result = tts.setLanguage(new Locale("pt", "BR"));
                ttsReady = (result != TextToSpeech.LANG_MISSING_DATA
                        && result != TextToSpeech.LANG_NOT_SUPPORTED);
            }
        });

        atualizarStatusRadar();

        // ---------- Salvar ----------
        btnSave.setOnClickListener(v -> {
            String key = edtApiKey.getText().toString().trim();
            String gcloudKey = edtGoogleCloudKey.getText().toString().trim();
            String profile = edtProfile.getText().toString().trim();
            String memory = edtMemory.getText().toString().trim();

            if (key.isEmpty()) {
                Toast.makeText(this, "Cole sua chave da API MiMo primeiro.", Toast.LENGTH_SHORT).show();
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

            txtStatus.setText("Tudo salvo. O MiMo já te conhece melhor.");
            Toast.makeText(this, "Ajustes salvos", Toast.LENGTH_SHORT).show();
        });

        btnTestVoice.setOnClickListener(v -> testSelectedVoice());

        // ---------- Radar MiMo ----------
        txtStatus.setOnClickListener(v -> mostrarControleDoRadar());
    }

    @Override
    protected void onResume() {
        super.onResume();
        atualizarStatusRadar();
    }

    // ==================== RADAR MIMO ====================

    private void atualizarStatusRadar() {
        if (txtStatus == null) {
            return;
        }
        try {
            if (NotificationHelper.temPermissao(this)) {
                int total = NotificationHelper.contar(this);
                int sistema = NotificationHelper.contarSistema(this);
                txtStatus.setText("Radar MiMo ligado • " + total
                        + (total == 1 ? " notificação guardada" : " notificações guardadas")
                        + " • " + sistema + " do sistema. Toque aqui para gerenciar.");
            } else {
                txtStatus.setText("Radar MiMo desligado. Toque aqui para gerenciar.");
            }
        } catch (Exception ignored) {
        }
    }

    private void mostrarControleDoRadar() {
        boolean ligado = NotificationHelper.temPermissao(this);

        if (!ligado) {
            new AlertDialog.Builder(this)
                    .setTitle("Radar MiMo")
                    .setMessage("O Radar MiMo está desligado.\n\n"
                            + "Quando ligado, ele lê as notificações do celular para "
                            + "resumir o que importa. Tudo fica guardado apenas no aparelho, "
                            + "e códigos de verificação aparecem escondidos.\n\n"
                            + "Na próxima tela, procure por Super MiMo e ligue o interruptor.")
                    .setPositiveButton("Abrir configurações", (d, w) -> {
                        try {
                            startActivity(NotificationHelper.abrirTelaDePermissao());
                        } catch (Exception e) {
                            txtStatus.setText("Abra Acesso a notificações e ative o Super MiMo por lá.");
                        }
                    })
                    .setNegativeButton("Fechar", null)
                    .show();
            return;
        }

        int total = NotificationHelper.contar(this);
        int sistema = NotificationHelper.contarSistema(this);
        int apps = NotificationHelper.contarApps(this);
        boolean incluirSistema = NotificationHelper.incluirSistema(this);

        String mensagem = "O Radar MiMo está ligado.\n\n"
                + "Notificações guardadas: " + total + "\n"
                + "Sendo do sistema: " + sistema + "\n"
                + "Aplicativos monitorados: " + apps + "\n"
                + "Notificações do sistema: " + (incluirSistema ? "incluídas" : "ignoradas") + "\n\n"
                + "As notificações do sistema trazem coisas como atualizações de segurança, "
                + "bateria, armazenamento e permissões.";

        new AlertDialog.Builder(this)
                .setTitle("Radar MiMo")
                .setMessage(mensagem)
                .setPositiveButton(incluirSistema ? "Ignorar sistema" : "Incluir sistema",
                        (d, w) -> {
                            boolean novo = !incluirSistema;
                            NotificationHelper.setIncluirSistema(SettingsActivity.this, novo);
                            if (!novo) {
                                NotificationHelper.limparSistema(SettingsActivity.this);
                            }
                            atualizarStatusRadar();
                            Toast.makeText(SettingsActivity.this,
                                    novo ? "Notificações do sistema agora entram no Radar"
                                         : "Notificações do sistema foram ignoradas",
                                    Toast.LENGTH_SHORT).show();
                        })
                .setNeutralButton("Limpar tudo", (d, w) -> {
                    NotificationHelper.limparTudo(SettingsActivity.this);
                    txtStatus.setText("Radar MiMo limpo. Nenhuma notificação guardada.");
                    Toast.makeText(SettingsActivity.this, "Radar limpo", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Fechar", null)
                .show();
    }

    // ==================== TESTE DE VOZ ====================

    private void testSelectedVoice() {
        String phrase = "Olá, Ricardo! Eu sou o MiMo. Essa é a minha voz.";
        String clean = phrase.replaceAll("[*_#`]", "");

        int selected = radioVoice.getCheckedRadioButtonId();

        if (selected == R.id.radioVoiceGcloud) {
            String key = edtGoogleCloudKey.getText().toString().trim();
            if (key.isEmpty()) {
                txtStatus.setText("Cole a chave do Google Cloud no campo acima primeiro.");
                return;
            }
            String voiceName = radioGcloudVoice.getCheckedRadioButtonId() == R.id.radioGcloudWavenetB
                    ? "pt-BR-Wavenet-B" : "pt-BR-Neural2-B";

            txtStatus.setText("Testando a voz masculina natural (" + voiceName + ")…");
            new GoogleCloudVoiceApi().synthesize(key, clean, voiceName, new GoogleCloudVoiceApi.VoiceListener() {
                @Override
                public void onSuccess(byte[] audioBytes) {
                    runOnUiThread(() -> {
                        playAudioBytes(audioBytes, "mp3");
                        txtStatus.setText("Voz masculina natural funcionando (" + voiceName + ").");
                    });
                }

                @Override
                public void onError(String error) {
                    runOnUiThread(() -> txtStatus.setText(error));
                }
            });

        } else if (selected == R.id.radioVoiceMimo) {
            String key = edtApiKey.getText().toString().trim();
            if (key.isEmpty()) {
                txtStatus.setText("Cole a chave da API MiMo no campo acima primeiro.");
                return;
            }
            String voiceId = radioVoiceId.getCheckedRadioButtonId() == R.id.radioVoiceDean ? "Dean" : "Milo";

            txtStatus.setText("Testando a voz do MiMo (" + voiceId + ")…");
            new MiMoVoiceApi().synthesize(key, clean, voiceId, new MiMoVoiceApi.VoiceListener() {
                @Override
                public void onSuccess(byte[] audioBytes) {
                    runOnUiThread(() -> {
                        playAudioBytes(audioBytes, "wav");
                        txtStatus.setText("Voz do MiMo funcionando (" + voiceId + ").");
                    });
                }

                @Override
                public void onError(String error) {
                    runOnUiThread(() -> txtStatus.setText(error));
                }
            });

        } else {
            if (ttsReady && tts != null) {
                if (checkGoogleMale.isChecked()) {
                    tts.setPitch(0.85f);
                } else {
                    tts.setPitch(1.0f);
                }
                tts.setSpeechRate(1.0f);
                tts.speak(phrase, TextToSpeech.QUEUE_FLUSH, null, "teste_voz");
                txtStatus.setText("Voz local do Google funcionando"
                        + (checkGoogleMale.isChecked() ? " (tom mais grave)." : "."));
            } else {
                txtStatus.setText("Voz local do Google não disponível neste aparelho.");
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
            txtStatus.setText("Não consegui tocar o áudio: " + e.getMessage());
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
