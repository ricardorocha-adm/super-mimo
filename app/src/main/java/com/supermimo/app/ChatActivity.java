package com.supermimo.app;

import android.content.Intent;
import android.graphics.Rect;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Super MiMo — Tela 2: Espaco de Conversa.
 * Ambiente limpo, focado apenas no dialogo, aberto pelo botao central do robo
 * ou quando o usuario aciona o MiMo como assistente digital do celular.
 *
 * Novidade: o MiMo recebe o CONTEXTO REAL do celular — data e hora, cidade,
 * clima e proximo compromisso — para responder com verdade sobre o mundo.
 */
public class ChatActivity extends AppCompatActivity {

    private MemoryStore store;
    private MiMoApi api;
    private MiMoVoiceApi voiceApi;
    private GoogleCloudVoiceApi googleCloudVoice;
    private ChatAdapter adapter;

    private RecyclerView chatList;
    private EditText edtMessage;
    private TextView txtTyping, txtChatStatus;
    private View viewChatDot, viewChatDot2;
    private ImageView btnSoundToggle;

    private TextToSpeech tts;
    private MediaPlayer mediaPlayer;
    private boolean ttsReady = false, waiting = false, avisoVozMostrado = false;

    private ActivityResultLauncher<Intent> speechLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat);

        store = new MemoryStore(this);
        api = new MiMoApi();
        voiceApi = new MiMoVoiceApi();
        googleCloudVoice = new GoogleCloudVoiceApi();

        chatList = findViewById(R.id.chatList);
        edtMessage = findViewById(R.id.edtMessage);
        txtTyping = findViewById(R.id.txtTyping);
        txtChatStatus = findViewById(R.id.txtChatStatus);
        viewChatDot = findViewById(R.id.viewChatDot);
        viewChatDot2 = findViewById(R.id.viewChatDot2);
        btnSoundToggle = findViewById(R.id.btnSoundToggle);

        ImageView btnBack = findViewById(R.id.btnBack);
        ImageView btnChatSearch = findViewById(R.id.btnChatSearch);
        ImageView btnChatSettings = findViewById(R.id.btnChatSettings);
        ImageView btnPlus = findViewById(R.id.btnPlus);
        ImageView btnMic = findViewById(R.id.btnMic);
        ImageView btnLive = findViewById(R.id.btnLive);
        ImageView btnSend = findViewById(R.id.btnSend);

        updateStatus();
        updateSoundIcon();

        adapter = new ChatAdapter();
        LinearLayoutManager lm = new LinearLayoutManager(this);
        lm.setStackFromEnd(true);
        chatList.setLayoutManager(lm);
        chatList.setAdapter(adapter);
        adapter.setOnAvatarClick(this::speakLastAnswer);

        adapter.setMessages(store.loadChat());
        if (adapter.getMessages().isEmpty()) {
            addWelcomeMessage();
        }
        scrollToBottom();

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

        View navBar = findViewById(R.id.navBar);
        if (navBar != null) {
            new NavBarHelper(this, navBar, NavBarHelper.TAB_MIMO);
        }

        btnBack.setOnClickListener(v -> finish());
        btnSoundToggle.setOnClickListener(v -> toggleSound());
        btnChatSearch.setOnClickListener(v ->
                startActivity(new Intent(this, SearchActivity.class)));
        btnChatSettings.setOnClickListener(v -> showChatSettings());
        btnSend.setOnClickListener(v -> sendMessage());
        btnMic.setOnClickListener(v -> startVoiceInput());
        btnLive.setOnClickListener(v -> Toast.makeText(this,
                "Conversa por voz ao vivo chega no próximo pacote", Toast.LENGTH_SHORT).show());
        btnPlus.setOnClickListener(v -> showPlusMenu());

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

        String prompt = getIntent().getStringExtra(MainActivity.EXTRA_PROMPT);
        if (prompt != null && !prompt.isEmpty()) {
            edtMessage.setText(prompt);
            edtMessage.postDelayed(this::sendMessage, 350);
        } else {
            focusInput(true);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateStatus();
        updateSoundIcon();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == AssistantHelper.REQUEST_ASSISTANT_ROLE) {
            if (resultCode == RESULT_OK) {
                Toast.makeText(this,
                        "Pronto! O Super MiMo agora é o seu assistente digital.",
                        Toast.LENGTH_LONG).show();
            } else {
                AssistantHelper.showManualInstructions(this);
            }
        }
    }

    // ==================== STATUS ====================

    private void updateStatus() {
        boolean online = isOnline();
        int dot = online ? R.drawable.bg_dot_green : R.drawable.bg_dot_gray;
        viewChatDot.setBackgroundResource(dot);
        viewChatDot2.setBackgroundResource(dot);
        txtChatStatus.setText(online ? "Conectado • Ativo" : "Sem internet • Funções locais");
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

    // ==================== SOM ====================

    private void toggleSound() {
        boolean novo = !store.isSoundOn();
        store.setSoundOn(novo);
        if (!novo) {
            stopSpeaking();
        }
        updateSoundIcon();
        Toast.makeText(this,
                novo ? "Voz do MiMo ligada" : "Voz do MiMo desligada",
                Toast.LENGTH_SHORT).show();
    }

    private void updateSoundIcon() {
        if (btnSoundToggle == null) {
            return;
        }
        if (store.isSoundOn()) {
            btnSoundToggle.setImageResource(R.drawable.ic_volume_on);
            btnSoundToggle.setAlpha(1.0f);
        } else {
            btnSoundToggle.setImageResource(R.drawable.ic_volume_off);
            btnSoundToggle.setAlpha(0.75f);
        }
    }

    // ==================== COMPLEMENTOS ====================

    private void showChatSettings() {
        String[] options = {
                "Perfil e ajustes do MiMo",
                "Definir como assistente do celular",
                "Limpar conversa"
        };
        new AlertDialog.Builder(this)
                .setTitle("Ajustes da conversa")
                .setItems(options, (d, which) -> {
                    if (which == 0) {
                        startActivity(new Intent(this, SettingsActivity.class));
                    } else if (which == 1) {
                        AssistantHelper.requestAssistantRole(this);
                    } else {
                        confirmClearChat();
                    }
                })
                .setNegativeButton("Fechar", null)
                .show();
    }

    private void confirmClearChat() {
        new AlertDialog.Builder(this)
                .setTitle("Limpar conversa")
                .setMessage("Isso apaga o histórico desta conversa. Deseja continuar?")
                .setPositiveButton("Limpar", (d, w) -> {
                    adapter.setMessages(new ArrayList<>());
                    store.saveChat(adapter.getMessages());
                    addWelcomeMessage();
                    scrollToBottom();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void showPlusMenu() {
        String[] options = {"Câmera (chega em breve)", "Anexar arquivo (chega em breve)"};
        new AlertDialog.Builder(this)
                .setTitle("Adicionar")
                .setItems(options, (d, which) ->
                        Toast.makeText(this, options[which], Toast.LENGTH_SHORT).show())
                .setNegativeButton("Fechar", null)
                .show();
    }

    // ==================== CONVERSA ====================

    private void addWelcomeMessage() {
        String name = extractName();
        String welcome = "Olá" + (name.isEmpty() ? "!" : ", " + name + "!") + " Eu sou o MiMo, seu assistente pessoal.\n\n"
                + "Pode perguntar qualquer coisa, mandar uma tarefa ou só bater um papo. "
                + "Eu sei onde você está, como está o tempo aí e o que vem pela frente na sua agenda. "
                + "Quanto mais conversamos, mais eu fico do seu jeito.";
        adapter.addMessage(new MemoryStore.ChatMessage("assistant", welcome));
        store.saveChat(adapter.getMessages());
    }

    private void sendMessage() {
        String text = edtMessage.getText().toString().trim();
        if (text.isEmpty() || waiting) {
            return;
        }

        if (!store.hasApiKey()) {
            Toast.makeText(this, "Configure sua chave da API no perfil", Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, SettingsActivity.class));
            return;
        }

        edtMessage.setText("");
        adapter.addMessage(new MemoryStore.ChatMessage("user", text));
        store.saveChat(adapter.getMessages());
        scrollToBottom();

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
                            adapter.addMessage(new MemoryStore.ChatMessage("assistant",
                                    "Não consegui responder agora. " + error));
                            scrollToBottom();
                            focusInput(true);
                        });
                    }
                });
    }

    /**
     * Monta a personalidade do MiMo e entrega a ele o CONTEXTO REAL do celular:
     * data e hora de agora, cidade, clima e proximo compromisso da agenda.
     * Assim ele responde com verdade sobre o mundo, e nao com achismo.
     */
    private String buildSystemPrompt() {
        StringBuilder sb = new StringBuilder();
        sb.append("Seu nome e MiMo. Voce e o assistente pessoal do app Super MiMo, ")
          .append("criado para ser prestativo, elegante, direto e caloroso. ")
          .append("Responda sempre em portugues do Brasil, de forma clara e organizada. ")
          .append("Use **negrito** para destaques, titulos em linhas proprias e listas com hifen. ")
          .append("NUNCA use emojis coloridos nas respostas: no lugar deles, escreva titulos limpos em negrito. ")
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

        sb.append("\n\n").append(buildRealContext());

        return sb.toString();
    }

    /** Contexto real do aparelho, atualizado a cada pergunta. */
    private String buildRealContext() {
        StringBuilder sb = new StringBuilder();
        sb.append("INFORMACOES REAIS DO CELULAR DO USUARIO AGORA ")
          .append("(use estes dados como verdade ao responder; ")
          .append("nunca invente clima, cidade ou compromisso diferente destes):\n");

        try {
            SimpleDateFormat fmt = new SimpleDateFormat("EEEE, dd 'de' MMMM 'de' yyyy, HH:mm",
                    new Locale("pt", "BR"));
            sb.append("- Data e hora agora: ").append(fmt.format(new Date())).append("\n");
        } catch (Exception ignored) {
        }

        String place = store.getPlace();
        if (!place.isEmpty()) {
            sb.append("- O usuario esta em: ").append(place).append("\n");
        } else {
            sb.append("- Localizacao do usuario: ainda nao autorizada\n");
        }

        String weather = store.getWeather();
        String weatherDesc = store.getWeatherDesc();
        if (!weather.isEmpty()) {
            sb.append("- Clima agora nesse local: ").append(weather);
            if (!weatherDesc.isEmpty()) {
                sb.append(", ").append(weatherDesc.toLowerCase(new Locale("pt", "BR")));
            }
            sb.append("\n");
        } else {
            sb.append("- Clima: ainda nao consultado\n");
        }

        if (AgendaHelper.temPermissao(this)) {
            AgendaHelper.ProximoResultado r = AgendaHelper.buscarProximoCompromisso(this);
            if (r.semPermissao) {
                sb.append("- Agenda: sem permissao de leitura\n");
            } else if (r.evento == null) {
                sb.append("- Agenda: nenhum compromisso marcado nas proximas semanas\n");
            } else {
                String quando = AgendaHelper.formatarQuando(r.evento.inicio, r.evento.diaInteiro);
                sb.append("- Proximo compromisso na agenda: ")
                  .append(r.evento.titulo.isEmpty() ? "sem titulo" : r.evento.titulo);
                if (!quando.isEmpty()) {
                    sb.append(", ").append(quando);
                }
                if (r.evento.local != null && !r.evento.local.isEmpty()) {
                    sb.append(", em ").append(r.evento.local);
                }
                sb.append("\n");
                if (r.totalProximos > 1) {
                    sb.append("- Total de compromissos nas proximas semanas: ")
                      .append(r.totalProximos).append("\n");
                }
            }
        } else {
            sb.append("- Agenda: o usuario ainda nao autorizou a leitura do calendario\n");
            String guardado = store.getNextEventTitle();
            if (!guardado.isEmpty()) {
                sb.append("- Ultimo compromisso conhecido: ").append(guardado);
                String quando = store.getNextEventWhen();
                if (!quando.isEmpty()) {
                    sb.append(", ").append(quando);
                }
                sb.append("\n");
            }
        }

        sb.append("\nQuando o usuario perguntar sobre tempo, local ou agenda, ")
          .append("responda usando exatamente estas informacoes, de forma natural e simpatica. ")
          .append("Se algum dado estiver como 'nao autorizado' ou 'nao consultado', ")
          .append("diga isso com delicadeza e explique que basta autorizar no painel inicial.");

        return sb.toString();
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
                            runOnUiThread(() -> Toast.makeText(ChatActivity.this,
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
            showKeyboardWithRetry(350);
            showKeyboardWithRetry(900);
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
