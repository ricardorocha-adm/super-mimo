package com.supermimo.app;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;
import android.view.animation.AnimationSet;
import android.view.animation.ScaleAnimation;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Super MiMo — tela principal no formato do novo layout.
 * - Topo inteligente que encolhe ao enviar a primeira mensagem.
 * - "Pensando..." embaixo, colado na caixa de texto.
 * - Conversa com rolagem livre (para cima e para baixo).
 * - Barra de digitacao e menu inferior sempre visiveis.
 */
public class MainActivity extends AppCompatActivity {

    private MemoryStore store;
    private MiMoApi api;
    private MiMoVoiceApi voiceApi;
    private GoogleCloudVoiceApi googleCloudVoice;
    private ChatAdapter adapter;

    private RecyclerView chatList;
    private EditText edtMessage;
    private TextView txtTyping, txtGreeting, txtWeather, txtStatusPill, txtPulso;
    private View viewStatusDot, txtTitle, rowGreeting, pulsoStrip, shortcutsRow, imgMascot;
    private TextView lblHome, lblAgents, lblHistory, lblSpaces;

    private TextToSpeech tts;
    private MediaPlayer mediaPlayer;
    private boolean ttsReady = false, waiting = false, avisoVozMostrado = false;
    private boolean headerCollapsed = false;

    private ActivityResultLauncher<Intent> speechLauncher;
    private ActivityResultLauncher<String> locationPermission;
    private FusedLocationProviderClient fusedLocation;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        store = new MemoryStore(this);
        api = new MiMoApi();
        voiceApi = new MiMoVoiceApi();
        googleCloudVoice = new GoogleCloudVoiceApi();
        fusedLocation = LocationServices.getFusedLocationProviderClient(this);

        txtTitle = findViewById(R.id.txtTitle);
        rowGreeting = findViewById(R.id.rowGreeting);
        pulsoStrip = findViewById(R.id.pulsoStrip);
        shortcutsRow = findViewById(R.id.shortcutsRow);
        imgMascot = findViewById(R.id.imgMascot);

        chatList = findViewById(R.id.chatList);
        edtMessage = findViewById(R.id.edtMessage);
        txtTyping = findViewById(R.id.txtTyping);
        txtGreeting = findViewById(R.id.txtGreeting);
        txtWeather = findViewById(R.id.txtWeather);
        txtStatusPill = findViewById(R.id.txtStatusPill);
        txtPulso = findViewById(R.id.txtPulso);
        viewStatusDot = findViewById(R.id.viewStatusDot);

        lblHome = findViewById(R.id.lblHome);
        lblAgents = findViewById(R.id.lblAgents);
        lblHistory = findViewById(R.id.lblHistory);
        lblSpaces = findViewById(R.id.lblSpaces);

        ImageView btnSettings = findViewById(R.id.btnSettings);
        ImageView btnSearch = findViewById(R.id.btnSearch);
        ImageView btnPlus = findViewById(R.id.btnPlus);
        ImageView btnMic = findViewById(R.id.btnMic);
        ImageView btnLive = findViewById(R.id.btnLive);
        ImageView btnSend = findViewById(R.id.btnSend);

        // ---------- Saudacao + clima ----------
        updateGreeting(null);
        startMascotPulse();
        updateStatusPill();
        updatePulso();

        locationPermission = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    if (granted) {
                        loadLocationAndWeather();
                    } else {
                        txtGreeting.setText(greetingPrefix() + firstName());
                        txtWeather.setText("—");
                    }
                });

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            loadLocationAndWeather();
        } else {
            locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION);
        }

        // ---------- Conversa ----------
        adapter = new ChatAdapter();
        LinearLayoutManager lm = new LinearLayoutManager(this);
        lm.setStackFromEnd(true);
        chatList.setLayoutManager(lm);
        chatList.setAdapter(adapter);
        adapter.setOnAvatarClick(this::speakLastAnswer);

        adapter.setMessages(store.loadChat());
        if (adapter.getMessages().isEmpty()) {
            addWelcomeMessage();
        } else {
            collapseHeader(false);
        }
        scrollToBottom();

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

        // ---------- Botoes ----------
        btnSettings.setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));
        btnSearch.setOnClickListener(v ->
                startActivity(new Intent(this, SearchActivity.class)));
        btnSend.setOnClickListener(v -> sendMessage());
        btnMic.setOnClickListener(v -> startVoiceInput());
        btnLive.setOnClickListener(v -> startLiveVoice());
        btnPlus.setOnClickListener(v -> showPlusMenu());

        // ---------- Atalhos rapidos ----------
        findViewById(R.id.chipOrganize).setOnClickListener(v -> sendQuickPrompt(
                "Organize meu dia: sugira uma priorização inteligente para hoje."));
        findViewById(R.id.chipApps).setOnClickListener(v -> sendQuickPrompt(
                "Quais aplicativos você pode me ajudar a usar no meu celular?"));
        findViewById(R.id.chipChat).setOnClickListener(v -> {
            focusInput(true);
            Toast.makeText(this, "Pode falar comigo 💬", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.chipFiles).setOnClickListener(v -> sendQuickPrompt(
                "Como você pode me ajudar a encontrar arquivos no celular?"));
        findViewById(R.id.chipAuto).setOnClickListener(v -> sendQuickPrompt(
                "Que tarefas automáticas você pode fazer por mim no dia a dia?"));

        // ---------- O Pulso abre o resumo ----------
        pulsoStrip.setOnClickListener(v -> sendQuickPrompt(
                "Me dê um resumo curto do que conversamos até agora e do que está pendente."));

        // ---------- Menu inferior ----------
        findViewById(R.id.tabHome).setOnClickListener(v -> {
            selectTab(0);
            scrollToBottom();
        });
        findViewById(R.id.tabAgents).setOnClickListener(v -> {
            selectTab(1);
            Toast.makeText(this, "Biblioteca de Agentes chega no Pacote 5 🤖", Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.tabHistory).setOnClickListener(v -> {
            selectTab(2);
            startActivity(new Intent(this, HistoryActivity.class));
        });
        findViewById(R.id.tabSpaces).setOnClickListener(v -> {
            selectTab(3);
            Toast.makeText(this, "Espaços de trabalho chegam já já 🗂", Toast.LENGTH_SHORT).show();
        });
        selectTab(0);

        // ---------- Microfone ----------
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
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateStatusPill();
        updatePulso();
    }

    // ==================== TOPO INTELIGENTE ====================

    private void collapseHeader(boolean animate) {
        if (headerCollapsed) {
            return;
        }
        headerCollapsed = true;
        View[] parts = {txtTitle, rowGreeting, pulsoStrip, shortcutsRow};
        for (View v : parts) {
            if (animate) {
                v.animate().alpha(0f).setDuration(260).withEndAction(() ->
                        v.setVisibility(View.GONE)).start();
            } else {
                v.setVisibility(View.GONE);
            }
        }
    }

    // ==================== LOCAL E CLIMA ====================

    private void loadLocationAndWeather() {
        try {
            fusedLocation.getLastLocation().addOnSuccessListener(location -> {
                if (location != null) {
                    String place = resolvePlace(location);
                    updateGreeting(place);
                    loadWeather(location);
                } else {
                    updateGreeting(null);
                }
            }).addOnFailureListener(e -> updateGreeting(null));
        } catch (SecurityException e) {
            updateGreeting(null);
        }
    }

    private String resolvePlace(Location location) {
        try {
            Geocoder geo = new Geocoder(this, new Locale("pt", "BR"));
            List<Address> list = geo.getFromLocation(location.getLatitude(),
                    location.getLongitude(), 1);
            if (list != null && !list.isEmpty()) {
                Address a = list.get(0);
                String city = a.getLocality();
                String country = a.getCountryName();
                if (city != null && country != null) {
                    return city + ", " + country;
                }
                if (city != null) {
                    return city;
                }
                if (country != null) {
                    return country;
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private void loadWeather(Location location) {
        new Thread(() -> {
            try {
                String urlStr = "https://api.open-meteo.com/v1/forecast?latitude="
                        + location.getLatitude() + "&longitude=" + location.getLongitude()
                        + "&current=temperature_2m";
                HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);

                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(conn.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line);
                }
                reader.close();

                JSONObject json = new JSONObject(sb.toString());
                double temp = json.getJSONObject("current").getDouble("temperature_2m");
                int t = (int) Math.round(temp);

                runOnUiThread(() -> txtWeather.setText("☁ " + t + "°C"));
            } catch (Exception e) {
                runOnUiThread(() -> txtWeather.setText("—"));
            }
        }).start();
    }

    private String greetingPrefix() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (hour >= 5 && hour < 12) {
            return "Bom dia";
        } else if (hour >= 12 && hour < 18) {
            return "Boa tarde";
        } else {
            return "Boa noite";
        }
    }

    private String firstName() {
        String full = extractName();
        return full.isEmpty() ? "" : ", " + full;
    }

    private void updateGreeting(String place) {
        StringBuilder sb = new StringBuilder(greetingPrefix()).append(firstName());
        if (place != null && !place.isEmpty()) {
            sb.append(" • ").append(place);
        }
        txtGreeting.setText(sb.toString());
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
                    if (Character.isLetter(c)) {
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

    // ==================== PULSO E MASCOTE ====================

    private void updatePulso() {
        int total = adapter != null ? adapter.getItemCount() : 0;
        int minhas = 0;
        if (adapter != null) {
            for (MemoryStore.ChatMessage m : adapter.getMessages()) {
                if ("user".equals(m.role)) {
                    minhas++;
                }
            }
        }
        if (minhas == 0) {
            txtPulso.setText("tudo em dia por aqui");
        } else {
            txtPulso.setText(total + " mensagens • agenda em dia");
        }
    }

    private void startMascotPulse() {
        if (imgMascot == null) {
            return;
        }
        AnimationSet set = new AnimationSet(true);
        ScaleAnimation scale = new ScaleAnimation(1.0f, 1.08f, 1.0f, 1.08f,
                Animation.RELATIVE_TO_SELF, 0.5f, Animation.RELATIVE_TO_SELF, 0.5f);
        scale.setDuration(1800);
        scale.setRepeatMode(Animation.REVERSE);
        scale.setRepeatCount(Animation.INFINITE);
        AlphaAnimation alpha = new AlphaAnimation(0.85f, 1.0f);
        alpha.setDuration(1800);
        alpha.setRepeatMode(Animation.REVERSE);
        alpha.setRepeatCount(Animation.INFINITE);
        set.addAnimation(scale);
        set.addAnimation(alpha);
        imgMascot.startAnimation(set);
    }

    private void updateStatusPill() {
        if (isOnline()) {
            viewStatusDot.setBackgroundResource(R.drawable.bg_dot_green);
            txtStatusPill.setText("MiMo • Conectado ao Xiaomi 17 Ultra");
        } else {
            viewStatusDot.setBackgroundResource(R.drawable.bg_dot_gray);
            txtStatusPill.setText("MiMo • Sem internet • Funções locais");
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

    // ==================== MENU E BOTOES ====================

    private void selectTab(int index) {
        int active = ContextCompat.getColor(this, R.color.ciano);
        int inactive = ContextCompat.getColor(this, R.color.texto_suave);
        lblHome.setTextColor(index == 0 ? active : inactive);
        lblAgents.setTextColor(index == 1 ? active : inactive);
        lblHistory.setTextColor(index == 2 ? active : inactive);
        lblSpaces.setTextColor(index == 3 ? active : inactive);
    }

    private void showPlusMenu() {
        String[] options = {"📷 Câmera (chega no Pacote 3)", "📎 Anexar arquivo (Pacote 3)"};
        new AlertDialog.Builder(this)
                .setTitle("Adicionar")
                .setItems(options, (d, which) ->
                        Toast.makeText(this, options[which], Toast.LENGTH_SHORT).show())
                .setNegativeButton("Fechar", null)
                .show();
    }

    private void startLiveVoice() {
        Toast.makeText(this, "Conversa por voz ao vivo chega no próximo pacote 🎙", Toast.LENGTH_SHORT).show();
    }

    // ==================== CONVERSA ====================

    private void addWelcomeMessage() {
        String name = extractName();
        String welcome = "Olá" + (name.isEmpty() ? "!" : ", " + name + "!") + " 💙 Eu sou o MiMo, seu assistente pessoal.\n\n"
                + "Pode perguntar qualquer coisa, mandar uma tarefa ou só bater um papo. "
                + "Para me deixar do seu jeito, toque no ícone de perfil lá em cima e me conte sobre você.";
        adapter.addMessage(new MemoryStore.ChatMessage("assistant", welcome));
        store.saveChat(adapter.getMessages());
    }

    private void sendMessage() {
        String text = edtMessage.getText().toString().trim();
        if (text.isEmpty() || waiting) {
            return;
        }

        if (!store.hasApiKey()) {
            Toast.makeText(this, "Configure sua chave da API no perfil 👤", Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, SettingsActivity.class));
            return;
        }

        edtMessage.setText("");
        adapter.addMessage(new MemoryStore.ChatMessage("user", text));
        store.saveChat(adapter.getMessages());

        collapseHeader(true);
        updatePulso();
        scrollToBottom();
        focusInput(true);

        waiting = true;
        txtTyping.setVisibility(View.VISIBLE);
        scrollToBottom();

        api.sendMessage(store.getApiKey(), buildSystemPrompt(),
                adapter.getMessages(), new MiMoApi.Listener() {
                    @Override
                    public void onSuccess(String answer) {
                        runOnUiThread(() -> {
                            waiting = false;
                            txtTyping.setVisibility(View.GONE);
                            adapter.addMessage(new MemoryStore.ChatMessage("assistant", answer));
                            store.saveChat(adapter.getMessages());
                            updatePulso();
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
                            adapter.addMessage(new MemoryStore.ChatMessage("assistant", "⚠️ " + error));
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

    private String buildSystemPrompt() {
        StringBuilder sb = new StringBuilder();
        sb.append("Seu nome e MiMo. Voce e o assistente pessoal do app Super MiMo, ")
          .append("criado para ser prestativo, elegante, direto e caloroso. ")
          .append("Responda sempre em portugues do Brasil, de forma clara e organizada. ")
          .append("Use **negrito** para destaques e listas com hifen quando ajudar a leitura. ")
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

    // ==================== VOZ ====================

    private void speakLastAnswer() {
        List<MemoryStore.ChatMessage> msgs = adapter.getMessages();
        for (int i = msgs.size() - 1; i >= 0; i--) {
            if (!"user".equals(msgs.get(i).role)) {
                speak(msgs.get(i).text);
                return;
            }
        }
    }

    private void speak(String text) {
        if (!store.isSoundOn()) {
            return;
        }
        String toSpeak = text.length() > 900 ? text.substring(0, 900) : text;
        String mode = store.getVoiceMode();
        if ("gcloud".equals(mode) && isOnline() && store.hasGoogleCloudKey()) {
            speakWithGoogleCloud(toSpeak);
        } else if ("mimo".equals(mode) && isOnline() && store.hasApiKey()) {
            speakWithMiMoVoice(toSpeak);
        } else {
            speakWithGoogle(toSpeak);
        }
    }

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
                                    "Voz Google Cloud falhou — usando reserva.",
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
        voiceApi.synthesize(store.getApiKey(), clean, store.getVoiceId(),
                new MiMoVoiceApi.VoiceListener() {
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
            speakWithGoogle("Não consegui tocar o áudio agora.");
        }
    }

    private void speakWithGoogle(String text) {
        if (ttsReady && tts != null) {
            tts.setPitch(store.isGoogleMaleVoice() ? 0.85f : 1.0f);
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

    // ==================== MICROFONE ====================

    private void startVoiceInput() {
        try {
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR");
            intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Fale com o MiMo");
            speechLauncher.launch(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Reconhecimento de voz não disponível.", Toast.LENGTH_LONG).show();
        }
    }

    // ==================== FOCO E ROLAGEM ====================

    private void focusInput(boolean showKeyboard) {
        edtMessage.setFocusableInTouchMode(true);
        edtMessage.requestFocus();
        edtMessage.setSelection(edtMessage.getText().length());
        if (showKeyboard) {
            showKeyboardWithRetry(300);
            showKeyboardWithRetry(900);
            showKeyboardWithRetry(1500);
        }
    }

    private void showKeyboardWithRetry(int delayMs) {
        edtMessage.postDelayed(() -> {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null && !isKeyboardVisible()) {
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

    private void scrollToBottom() {
        chatList.post(() -> {
            int count = adapter.getItemCount();
            if (count > 0) {
                chatList.scrollToPosition(count - 1);
            }
        });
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
