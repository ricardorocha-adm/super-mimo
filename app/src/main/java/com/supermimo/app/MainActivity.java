package com.supermimo.app;

import android.content.Intent;
import android.graphics.Rect;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.View;
import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;
import android.view.animation.AnimationSet;
import android.view.animation.ScaleAnimation;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Locale;

/**
 * Tela principal do Super MiMo — identidade Blue Dark.
 * Menu lateral deslizante (gaveta) com atalhos, nova conversa e controle de som.
 * Ciclo completo de foco, voz masculina natural, busca global e linha do tempo.
 */
public class MainActivity extends AppCompatActivity {

    private MemoryStore store;
    private MiMoApi api;
    private MiMoVoiceApi voiceApi;
    private GoogleCloudVoiceApi googleCloudVoice;
    private ChatAdapter adapter;
    private RecyclerView chatList;
    private ScrollView mainScroll;
    private EditText edtMessage;
    private TextView txtTyping;
    private TextView txtGreeting;
    private TextView txtSubtitle;
    private TextView txtStatusPill;
    private View viewStatusDot;
    private ImageButton btnSound;
    private DrawerLayout drawerLayout;
    private TextView drawerSound;
    private TextView txtDrawerName;
    private TextToSpeech tts;
    private MediaPlayer mediaPlayer;
    private boolean ttsReady = false;
    private boolean waiting = false;
    private boolean avisoVozMostrado = false;

    private ActivityResultLauncher<Intent> speechLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        store = new MemoryStore(this);
        api = new MiMoApi();
        voiceApi = new MiMoVoiceApi();
        googleCloudVoice = new GoogleCloudVoiceApi();

        drawerLayout = findViewById(R.id.drawerLayout);
        drawerSound = findViewById(R.id.drawerSound);
        txtDrawerName = findViewById(R.id.txtDrawerName);
        chatList = findViewById(R.id.chatList);
        mainScroll = findViewById(R.id.mainScroll);
        edtMessage = findViewById(R.id.edtMessage);
        txtTyping = findViewById(R.id.txtTyping);
        txtGreeting = findViewById(R.id.txtGreeting);
        txtSubtitle = findViewById(R.id.txtSubtitle);
        txtStatusPill = findViewById(R.id.txtStatusPill);
        viewStatusDot = findViewById(R.id.viewStatusDot);
        btnSound = findViewById(R.id.btnSound);

        TextView btnMenu = findViewById(R.id.btnMenu);
        TextView btnSettings = findViewById(R.id.btnSettings);
        TextView btnSend = findViewById(R.id.btnSend);
        TextView btnMic = findViewById(R.id.btnMic);
        TextView btnSearch = findViewById(R.id.btnSearch);
        TextView btnCamera = findViewById(R.id.btnCamera);
        TextView btnAttach = findViewById(R.id.btnAttach);

        TextView chipOrganize = findViewById(R.id.chipOrganize);
        TextView chipApps = findViewById(R.id.chipApps);
        TextView chipChat = findViewById(R.id.chipChat);
        TextView chipFiles = findViewById(R.id.chipFiles);
        TextView btnCheck1 = findViewById(R.id.btnCheck1);
        TextView tabHome = findViewById(R.id.tabHome);
        TextView tabSearch = findViewById(R.id.tabSearch);
        TextView tabHistory = findViewById(R.id.tabHistory);
        TextView tabSettings = findViewById(R.id.tabSettings);

        TextView drawerHome = findViewById(R.id.drawerHome);
        TextView drawerNewChat = findViewById(R.id.drawerNewChat);
        TextView drawerSearch = findViewById(R.id.drawerSearch);
        TextView drawerTimeline = findViewById(R.id.drawerTimeline);
        TextView drawerSettings = findViewById(R.id.drawerSettings);

        // ---------- Saudacao dinamica ----------
        updateGreeting();

        // ---------- Mascote com respiracao suave ----------
        startMascotPulse();

        // ---------- Pilula de status ----------
        updateStatusPill();

        // ---------- Lista de conversa ----------
        adapter = new ChatAdapter();
        chatList.setLayoutManager(new LinearLayoutManager(this));
        chatList.setAdapter(adapter);

        adapter.setMessages(store.loadChat());
        if (adapter.getMessages().isEmpty()) {
            addWelcomeMessage();
        }

        // ---------- Voz local (reserva) ----------
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int result = tts.setLanguage(new Locale("pt", "BR"));
                ttsReady = (result != TextToSpeech.LANG_MISSING_DATA
                        && result != TextToSpeech.LANG_NOT_SUPPORTED);
                if (ttsReady) {
                    tts.setSpeechRate(1.0f);
                    tts.setPitch(1.0f);
                }
            }
        });

        // ---------- Botao de som (liga/desliga voz) ----------
        updateSoundIcon();
        btnSound.setOnClickListener(v -> toggleSound());
        drawerSound.setOnClickListener(v -> toggleSound());

        // ---------- Menu lateral ----------
        btnMenu.setOnClickListener(v -> drawerLayout.openDrawer(GravityCompat.START));

        drawerHome.setOnClickListener(v -> {
            drawerLayout.closeDrawers();
            scrollToBottom();
        });
        drawerNewChat.setOnClickListener(v -> {
            drawerLayout.closeDrawers();
        });
        drawerNewChat.setOnClickListener(v -> confirmNewChat());
        drawerSearch.setOnClickListener(v -> {
            drawerLayout.closeDrawers();
            startActivity(new Intent(this, SearchActivity.class));
        });
        drawerTimeline.setOnClickListener(v -> {
            drawerLayout.closeDrawers();
            startActivity(new Intent(this, HistoryActivity.class));
        });
        drawerSettings.setOnClickListener(v -> {
            drawerLayout.closeDrawers();
            startActivity(new Intent(this, SettingsActivity.class));
        });

        // ---------- Ajustes e busca ----------
        btnSettings.setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));
        btnSearch.setOnClickListener(v ->
                startActivity(new Intent(this, SearchActivity.class)));

        // ---------- Camera e anexo ----------
        btnCamera.setOnClickListener(v ->
                Toast.makeText(this, "Câmera com visão chega no Pacote 3 📷", Toast.LENGTH_SHORT).show());
        btnAttach.setOnClickListener(v ->
                Toast.makeText(this, "Anexos chegam no Pacote 3 📎", Toast.LENGTH_SHORT).show());

        // ---------- Quick Actions ----------
        chipOrganize.setOnClickListener(v -> sendQuickPrompt(
                "Organize meu dia: sugira uma priorização inteligente para hoje."));
        chipApps.setOnClickListener(v -> sendQuickPrompt(
                "Quais aplicativos você pode me ajudar a usar no meu celular?"));
        chipChat.setOnClickListener(v -> {
            focusInput(true);
            Toast.makeText(this, "Pode falar comigo 💬", Toast.LENGTH_SHORT).show();
        });
        chipFiles.setOnClickListener(v -> sendQuickPrompt(
                "Como você pode me ajudar a encontrar arquivos no celular?"));
        btnCheck1.setOnClickListener(v -> sendQuickPrompt(
                "Me dê um resumo do que conversamos e do que tenho pendente."));

        // ---------- Barra inferior ----------
        tabHome.setOnClickListener(v -> scrollToBottom());
        tabSearch.setOnClickListener(v ->
                startActivity(new Intent(this, SearchActivity.class)));
        tabHistory.setOnClickListener(v ->
                startActivity(new Intent(this, HistoryActivity.class)));
        tabSettings.setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));

        // ---------- Enviar mensagem ----------
        btnSend.setOnClickListener(v -> sendMessage());

        // ---------- Microfone (falar) ----------
        speechLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        ArrayList<String> texts = result.getData()
                                .getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                        if (texts != null && !texts.isEmpty()) {
                            edtMessage.setText(texts.get(0));
                            sendMessage();
                        }
                    }
                });

        btnMic.setOnClickListener(v -> startVoiceInput());
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateStatusPill();
        updateSoundIcon();
        updateGreeting();
    }

    @Override
    public void onBackPressed() {
        // Se a gaveta estiver aberta, primeiro fecha ela
        if (drawerLayout.isDrawerOpen(GravityCompat.START)) {
            drawerLayout.closeDrawers();
        } else {
            super.onBackPressed();
        }
    }

    // ---------- Boas-vindas ----------
    private void addWelcomeMessage() {
        String welcome = "Olá, Ricardo! 💙 Eu sou o Mimo, seu assistente pessoal. "
                + "Pode perguntar qualquer coisa, mandar uma tarefa ou só bater um papo. "
                + "Para me deixar do seu jeito, toque na engrenagem lá em cima e me conte sobre você!";
        adapter.addMessage(new MemoryStore.ChatMessage("assistant", welcome));
        store.saveChat(adapter.getMessages());
    }

    // ---------- Nova conversa ----------
    private void confirmNewChat() {
        new AlertDialog.Builder(this)
                .setTitle("💬 Nova conversa")
                .setMessage("A conversa atual será apagada deste celular.\nDeseja começar do zero com o Mimo? 💙")
                .setPositiveButton("Sim, começar", (dialog, which) -> {
                    adapter.setMessages(new ArrayList<>());
                    addWelcomeMessage();
                    adapter.notifyDataSetChanged();
                    scrollToBottom();
                    Toast.makeText(this, "Conversa nova começando! 💙", Toast.LENGTH_SHORT).show();
                    focusInput(true);
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    // ---------- Som ----------
    private void toggleSound() {
        boolean newState = !store.isSoundOn();
        store.setSoundOn(newState);
        updateSoundIcon();
        if (!newState) {
            stopSpeaking();
        }
        Toast.makeText(this,
                newState ? "Voz do Mimo ativada 🔊" : "Voz do Mimo desativada 🔇",
                Toast.LENGTH_SHORT).show();
    }

    private void updateSoundIcon() {
        if (store.isSoundOn()) {
            btnSound.setImageResource(R.drawable.ic_sound_on);
            btnSound.setAlpha(1.0f);
            drawerSound.setText("🔊   Som do Mimo: ligado");
        } else {
            btnSound.setImageResource(R.drawable.ic_sound_off);
            btnSound.setAlpha(0.6f);
            drawerSound.setText("🔇   Som do Mimo: desligado");
        }
    }

    // ---------- Saudacao dinamica ----------
    private void updateGreeting() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String greeting;
        if (hour >= 5 && hour < 12) {
            greeting = "Bom dia";
        } else if (hour >= 12 && hour < 18) {
            greeting = "Boa tarde";
        } else {
            greeting = "Boa noite";
        }
        String name = extractName();
        if (name.isEmpty()) {
            txtGreeting.setText(greeting + " 👋");
            txtSubtitle.setText("Como posso ajudar você hoje?");
            txtDrawerName.setText("Olá! 💙");
        } else {
            txtGreeting.setText(greeting + ", " + name);
            txtSubtitle.setText("Como posso ajudar você, " + name + "?");
            txtDrawerName.setText("Olá, " + name + "! 💙");
        }
    }

    private String extractName() {
        String profile = store.getProfile();
        if (profile.isEmpty()) {
            return "";
        }
        try {
            String lower = profile.toLowerCase();
            int idx = lower.indexOf("me chamo ");
            if (idx >= 0) {
                String rest = profile.substring(idx + 9).trim();
                StringBuilder name = new StringBuilder();
                for (char c : rest.toCharArray()) {
                    if (Character.isLetter(c) || c == 'ã' || c == 'é' || c == 'í' || c == 'ó' || c == 'ú' || c == 'â' || c == 'ê' || c == 'ô') {
                        name.append(c);
                    } else {
                        break;
                    }
                }
                if (name.length() > 0) {
                    String n = name.toString();
                    return n.substring(0, 1).toUpperCase() + n.substring(1);
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    // ---------- Mascote com respiracao suave ----------
    private void startMascotPulse() {
        View mascot = findViewById(R.id.imgMascot);
        AnimationSet set = new AnimationSet(true);

        ScaleAnimation scale = new ScaleAnimation(
                1.0f, 1.05f, 1.0f, 1.05f,
                Animation.RELATIVE_TO_SELF, 0.5f,
                Animation.RELATIVE_TO_SELF, 0.5f);
        scale.setDuration(1800);
        scale.setRepeatMode(Animation.REVERSE);
        scale.setRepeatCount(Animation.INFINITE);

        AlphaAnimation alpha = new AlphaAnimation(0.92f, 1.0f);
        alpha.setDuration(1800);
        alpha.setRepeatMode(Animation.REVERSE);
        alpha.setRepeatCount(Animation.INFINITE);

        set.addAnimation(scale);
        set.addAnimation(alpha);
        mascot.startAnimation(set);
    }

    // ---------- Pilula de status ----------
    private void updateStatusPill() {
        boolean online = isOnline();
        if (online) {
            viewStatusDot.setBackgroundResource(R.drawable.bg_dot_green);
            txtStatusPill.setText("Mimo • Conectado ao Xiaomi 17 Ultra");
        } else {
            viewStatusDot.setBackgroundResource(R.drawable.bg_dot_gray);
            txtStatusPill.setText("Mimo • Sem internet • Funções locais");
        }
    }

    private boolean isOnline() {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager)
                    getSystemService(CONNECTIVITY_SERVICE);
            android.net.NetworkInfo net = cm.getActiveNetworkInfo();
            return net != null && net.isConnected();
        } catch (Exception e) {
            return true;
        }
    }

    // ---------- Foco automatico A PROVA DE HYPEROS ----------
    private void focusInput(boolean showKeyboard) {
        edtMessage.setFocusableInTouchMode(true);
        edtMessage.requestFocus();
        edtMessage.setSelection(edtMessage.getText().length());
        if (showKeyboard) {
            edtMessage.setShowSoftInputOnFocus(true);
            showKeyboardWithRetry(300);
            showKeyboardWithRetry(900);
            showKeyboardWithRetry(1500);
        }
    }

    private void showKeyboardWithRetry(int delayMs) {
        edtMessage.postDelayed(() -> {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm == null) {
                return;
            }
            if (!isKeyboardVisible()) {
                edtMessage.requestFocus();
                imm.showSoftInput(edtMessage, 0);
            }
        }, delayMs);
    }

    private boolean isKeyboardVisible() {
        View content = findViewById(android.R.id.content);
        if (content == null) {
            return false;
        }
        Rect r = new Rect();
        content.getWindowVisibleDisplayFrame(r);
        int screenHeight = content.getHeight();
        return (screenHeight - r.bottom) > (screenHeight * 0.15);
    }

    // ---------- Envio de mensagem ----------
    private void sendMessage() {
        String text = edtMessage.getText().toString().trim();
        if (text.isEmpty() || waiting) {
            return;
        }

        if (!store.hasApiKey()) {
            Toast.makeText(this,
                    "Configure sua chave da API nos Ajustes ⚙️",
                    Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, SettingsActivity.class));
            return;
        }

        edtMessage.setText("");
        adapter.addMessage(new MemoryStore.ChatMessage("user", text));
        store.saveChat(adapter.getMessages());
        scrollToBottom();

        focusInput(true);

        waiting = true;
        txtTyping.setVisibility(View.VISIBLE);
        txtSubtitle.setText("Pensando... 💭");
        scrollToBottom();

        api.sendMessage(store.getApiKey(), buildSystemPrompt(),
                adapter.getMessages(), new MiMoApi.Listener() {
                    @Override
                    public void onSuccess(String answer) {
                        runOnUiThread(() -> {
                            waiting = false;
                            txtTyping.setVisibility(View.GONE);
                            updateGreeting();
                            adapter.addMessage(new MemoryStore.ChatMessage("assistant", answer));
                            store.saveChat(adapter.getMessages());
                            scrollToBottom();
                            speak(answer);
                            focusInput(true);
                        });
                    }

                    @Override
                    public void onError(String error) {
                        runOnUiThread(() -> {
                            waiting = false;
                            txtTyping.setVisibility(View.GONE);
                            updateGreeting();
                            adapter.addMessage(new MemoryStore.ChatMessage("assistant",
                                    "⚠️ " + error));
                            scrollToBottom();
                            focusInput(true);
                        });
                    }
                });
    }

    private void sendQuickPrompt(String prompt) {
        edtMessage.setText(prompt);
        sendMessage();
    }

    // ---------- Personalidade: o carinhoso Mimo ----------
    private String buildSystemPrompt() {
        StringBuilder sb = new StringBuilder();
        sb.append("Seu nome e Mimo (carinhosamente). Voce e o assistente pessoal do app Super MiMo, ")
          .append("criado para ser prestativo, elegante, direto e caloroso — no melhor estilo da Xiaomi. ")
          .append("Responda sempre em portugues do Brasil, de forma clara e objetiva, com simpatia e naturalidade. ")
          .append("Use seu proprio nome 'Mimo' ao se referir a si mesmo. ")
          .append("Quando pedirem uma acao no celular que voce ainda nao executa, ")
          .append("explique com simpatia que essa funcao chegara em breve numa atualizacao.");

        String profile = store.getProfile();
        if (!profile.isEmpty()) {
            sb.append("\n\nSobre o usuario (siga sempre): ").append(profile);
        }

        String memory = store.getMemory();
        if (!memory.isEmpty()) {
            sb.append("\n\nMemorias e preferencias do usuario: ").append(memory);
        }

        return sb.toString();
    }

    // ---------- Resposta falada ----------
    private void speak(String text) {
        if (!store.isSoundOn()) {
            return;
        }

        String toSpeak = text;
        if (toSpeak.length() > 900) {
            toSpeak = toSpeak.substring(0, 900);
        }

        String mode = store.getVoiceMode();
        if ("gcloud".equals(mode) && isOnline() && store.hasGoogleCloudKey()) {
            speakWithGoogleCloud(toSpeak);
        } else if ("mimo".equals(mode) && isOnline() && store.hasApiKey()) {
            speakWithMiMoVoice(toSpeak);
        } else {
            speakWithGoogle(toSpeak);
        }
    }

    // ---------- Voz masculina natural do Google Cloud ----------
    private void speakWithGoogleCloud(String text) {
        String clean = text.replaceAll("[*_#`]", "");
        googleCloudVoice.synthesize(store.getGoogleCloudKey(), clean,
                store.getGoogleCloudVoice(), new GoogleCloudVoiceApi.VoiceListener() {
                    @Override
                    public void onSuccess(byte[] audioBytes) {
                        runOnUiThread(() -> playAudioBytes(audioBytes, "mp3"));
                    }

                    @Override
                    public void onError(String error) {
                        if (!avisoVozMostrado) {
                            avisoVozMostrado = true;
                            runOnUiThread(() -> Toast.makeText(MainActivity.this,
                                    "Voz Google Cloud falhou — usando reserva. Veja o motivo em Ajustes → Testar voz.",
                                    Toast.LENGTH_LONG).show());
                        }
                        runOnUiThread(() -> {
                            if (store.hasApiKey() && isOnline()) {
                                speakWithMiMoVoice(text);
                            } else {
                                speakWithGoogle(text);
                            }
                        });
                    }
                });
    }

    private void speakWithMiMoVoice(String text) {
        String clean = text.replaceAll("[*_#`]", "");
        String voiceId = store.getVoiceId();
        voiceApi.synthesize(store.getApiKey(), clean, voiceId, new MiMoVoiceApi.VoiceListener() {
            @Override
            public void onSuccess(byte[] audioBytes) {
                runOnUiThread(() -> playAudioBytes(audioBytes, "wav"));
            }

            @Override
            public void onError(String error) {
                runOnUiThread(() -> speakWithGoogle(text));
            }
        });
    }

    private void playAudioBytes(byte[] audioBytes, String extension) {
        try {
            stopSpeaking();

            File temp = new File(getCacheDir(), "mimo_voice." + extension);
            FileOutputStream fos = new FileOutputStream(temp);
            fos.write(audioBytes);
            fos.close();

            mediaPlayer = new MediaPlayer();
            mediaPlayer.setDataSource(temp.getAbsolutePath());
            mediaPlayer.prepare();
            mediaPlayer.start();
            mediaPlayer.setOnCompletionListener(mp -> stopSpeaking());
        } catch (Exception e) {
            speakWithGoogle("Não consegui tocar o áudio agora, pode me perguntar de novo?");
        }
    }

    // ---------- Voz do Google local ----------
    private void speakWithGoogle(String text) {
        if (ttsReady && tts != null) {
            if (store.isGoogleMaleVoice()) {
                tts.setPitch(0.85f);
            } else {
                tts.setPitch(1.0f);
            }
            tts.setSpeechRate(1.0f);
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "mimo_reply");
        }
    }

    private void stopSpeaking() {
        try {
            if (mediaPlayer != null) {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
                mediaPlayer.release();
                mediaPlayer = null;
            }
        } catch (Exception ignored) {
        }
        try {
            if (tts != null) {
                tts.stop();
            }
        } catch (Exception ignored) {
        }
    }

    // ---------- Entrada por voz ----------
    private void startVoiceInput() {
        try {
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR");
            intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Fale com o Mimo");
            speechLauncher.launch(intent);
        } catch (Exception e) {
            Toast.makeText(this,
                    "Reconhecimento de voz não disponível neste aparelho.",
                    Toast.LENGTH_LONG).show();
        }
    }

    // ---------- Rolagem automatica ----------
    private void scrollToBottom() {
        chatList.post(() -> {
            int count = adapter.getItemCount();
            if (count > 0) {
                chatList.scrollToPosition(count - 1);
            }
        });
        if (mainScroll != null) {
            mainScroll.post(() -> mainScroll.fullScroll(View.FOCUS_DOWN));
            mainScroll.postDelayed(() -> mainScroll.fullScroll(View.FOCUS_DOWN), 250);
            mainScroll.postDelayed(() -> mainScroll.fullScroll(View.FOCUS_DOWN), 600);
        }
    }

    @Override
    protected void onDestroy() {
        stopSpeaking();
        if (tts != null) {
            tts.shutdown();
        }
        super.onDestroy();
    }
}
