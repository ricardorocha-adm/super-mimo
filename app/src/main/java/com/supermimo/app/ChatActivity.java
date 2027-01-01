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
 * Novidades desta versao:
 *  - a data, a hora e o fuso horario sao enviados em mensagem de sistema
 *    separada, com prioridade maxima: o MiMo nunca mais erra o dia;
 *  - a agenda vai completa (ate 8 compromissos), e nao apenas um resumo;
 *  - o MiMo fica proibido de inventar menus, permissoes ou botoes que
 *    nao existem no app;
 *  - respostas chegam limpas, sem separadores "---".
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
                "Permissões do celular",
                "Limpar conversa"
        };
        new AlertDialog.Builder(this)
                .setTitle("Ajustes da conversa")
                .setItems(options, (d, which) -> {
                    if (which == 0) {
                        startActivity(new Intent(this, SettingsActivity.class));
                    } else if (which == 1) {
                        AssistantHelper.requestAssistantRole(this);
                    } else if (which == 2) {
                        showPermissionsDialog();
                    } else {
                        confirmClearChat();
                    }
                })
                .setNegativeButton("Fechar", null)
                .show();
    }

    /** Explica e pede as permissoes de localizacao e agenda. */
    private void showPermissionsDialog() {
        boolean temLocal = LocationHelper.temPermissao(this);
        boolean temAgenda = AgendaHelper.temPermissao(this);

        String mensagem = "Localização: " + (temLocal ? "autorizada" : "não autorizada")
                + "\nAgenda: " + (temAgenda ? "autorizada" : "não autorizada")
                + "\n\nAs duas permissões servem para o MiMo saber onde você está, "
                + "como está o tempo aí e quais são os seus compromissos. "
                + "Tudo fica guardado apenas no seu celular.";

        new AlertDialog.Builder(this)
                .setTitle("Permissões do celular")
                .setMessage(mensagem)
                .setPositiveButton("Autorizar agora", (d, w) -> {
                    ArrayList<String> faltando = new ArrayList<>();
                    if (!temLocal) {
                        faltando.add(android.Manifest.permission.ACCESS_FINE_LOCATION);
                        faltando.add(android.Manifest.permission.ACCESS_COARSE_LOCATION);
                    }
                    if (!temAgenda) {
                        faltando.add(android.Manifest.permission.READ_CALENDAR);
                    }
                    if (faltando.isEmpty()) {
                        Toast.makeText(this, "Tudo autorizado por aqui.", Toast.LENGTH_SHORT).show();
                    } else {
                        androidx.core.app.ActivityCompat.requestPermissions(this,
                                faltando.toArray(new String[0]), 1301);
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
                + "Eu sei que horas são aí, como está o tempo, onde você está e o que vem pela frente na sua agenda. "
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

        api.sendMessage(store.getApiKey(), buildPersonalityPrompt(), buildRealContext(),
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

    // ==================== PERSONALIDADE ====================

    /** Personalidade, perfil e memorias. Sem dados do aparelho. */
    private String buildPersonalityPrompt() {
        StringBuilder sb = new StringBuilder();
        sb.append("Seu nome e MiMo. Voce e o assistente pessoal do app Super MiMo, ")
          .append("criado para ser prestativo, elegante, direto e caloroso. ")
          .append("Responda sempre em portugues do Brasil, de forma clara e organizada. ")
          .append("Use **negrito** para destaques, titulos em linhas proprias e listas com hifen. ")
          .append("NUNCA use emojis coloridos nas respostas: no lugar deles, escreva titulos limpos em negrito. ")
          .append("Nao use linhas separadoras como ---. ")
          .append("Seja breve quando a pergunta for simples, e completo quando o usuario pedir detalhes. ");

        // Regras de honestidade sobre o proprio app
        sb.append("\n\nREGRAS SOBRE O APP SUPER MIMO (obrigatorias):\n")
          .append("- Nunca invente menus, botoes, telas, permissoes ou configuracoes que nao existam.\n")
          .append("- Se voce nao tiver uma informacao, diga apenas que ainda nao tem esse dado e sugira, ")
          .append("com delicadeza, abrir o painel inicial do app.\n")
          .append("- Nunca mande o usuario procurar algo que nao existe no Super MiMo.\n")
          .append("- Nunca diga que um compromisso 'ja passou' se ele consta na lista de proximos compromissos.\n");

        String profile = store.getProfile();
        if (!profile.isEmpty()) {
            sb.append("\nSobre o usuario (siga sempre): ").append(profile);
        }
        String memory = store.getMemory();
        if (!memory.isEmpty()) {
            sb.append("\n\nMemorias e preferencias do usuario: ").append(memory);
        }
        return sb.toString();
    }

    // ==================== DADOS REAIS DO CELULAR ====================

    /**
     * Mensagem de sistema separada, com os dados REAIS do aparelho agora:
     * data, hora, fuso horario, cidade, clima e agenda completa.
     * Enviada com prioridade maxima, para o MiMo nunca errar o dia.
     */
    private String buildRealContext() {
        StringBuilder sb = new StringBuilder();

        String dataExtenso = "";
        String horaAgora = "";
        String fuso = AgendaHelper.fusoHorarioAtual();

        try {
            Locale ptBr = new Locale("pt", "BR");
            Date agora = new Date();

            SimpleDateFormat diaFmt = new SimpleDateFormat("EEEE, dd 'de' MMMM 'de' yyyy", ptBr);
            dataExtenso = diaFmt.format(agora);

            SimpleDateFormat horaFmt = new SimpleDateFormat("HH:mm", ptBr);
            horaAgora = horaFmt.format(agora);
        } catch (Exception ignored) {
        }

        sb.append("DADOS REAIS E OBRIGATORIOS DO CELULAR DO USUARIO NESTE MOMENTO\n");
        sb.append("Estes dados vem do aparelho agora mesmo e sao a UNICA verdade sobre tempo, ")
          .append("lugar e agenda. Ignore qualquer outra nocao de data que voce tenha internamente.\n\n");

        if (!dataExtenso.isEmpty()) {
            sb.append("- HOJE E: ").append(dataExtenso).append("\n");
        }
        if (!horaAgora.isEmpty()) {
            sb.append("- HORA ATUAL: ").append(horaAgora).append("\n");
        }
        if (fuso != null && !fuso.isEmpty()) {
            sb.append("- FUSO HORARIO DO APARELHO: ").append(fuso).append("\n");
        }
        sb.append("\nREGRA ABSOLUTA SOBRE DATA: quando o usuario perguntar que dia e hoje, ")
          .append("que horas sao, que dia da semana e, ou qualquer coisa parecida, responda ")
          .append("EXATAMENTE com a data e a hora acima. Nunca invente outra data, ")
          .append("nunca diga que nao sabe, e nunca use datas do seu treinamento.\n\n");

        // Localizacao
        String place = store.getPlace();
        if (!place.isEmpty()) {
            sb.append("- LOCALIZACAO ATUAL DO USUARIO: ").append(place).append("\n");
        } else {
            sb.append("- LOCALIZACAO: ainda nao autorizada pelo usuario\n");
        }

        // Clima
        String weather = store.getWeather();
        String weatherDesc = store.getWeatherDesc();
        if (!weather.isEmpty()) {
            sb.append("- CLIMA AGORA NESSE LOCAL: ").append(weather);
            if (weatherDesc != null && !weatherDesc.isEmpty()) {
                sb.append(", ").append(weatherDesc.toLowerCase(new Locale("pt", "BR")));
            }
            sb.append("\n");
        } else {
            sb.append("- CLIMA: ainda nao consultado (basta abrir o painel inicial)\n");
        }

        sb.append("\n");

        // Agenda completa
        if (AgendaHelper.temPermissao(this)) {
            AgendaHelper.ProximoResultado r = AgendaHelper.buscarProximoCompromisso(this);

            if (r.semPermissao) {
                sb.append("- AGENDA: sem permissao de leitura\n");
            } else if (!r.erro.isEmpty()) {
                sb.append("- AGENDA: nao foi possivel ler agora\n");
            } else if (r.proximos == null || r.proximos.isEmpty()) {
                sb.append("- AGENDA: nenhum compromisso marcado para as proximas semanas\n");
            } else {
                sb.append("- AGENDA REAL DO USUARIO (proximos compromissos, em ordem):\n");
                sb.append(AgendaHelper.descreverLista(r.proximos));
                sb.append("- Total de compromissos encontrados nas proximas 4 semanas: ")
                  .append(r.totalProximos).append("\n");
                if (r.totalProximos > r.proximos.size()) {
                    sb.append("- Obs.: estou listando apenas os ").append(r.proximos.size())
                      .append(" primeiros de ").append(r.totalProximos).append(".\n");
                }
            }
        } else {
            sb.append("- AGENDA: o usuario ainda nao autorizou a leitura do calendario. ")
              .append("Neste caso, explique com simpatia que basta abrir o painel inicial ")
              .append("e tocar no cartao Agenda para autorizar.\n");

            String guardado = store.getNextEventTitle();
            if (!guardado.isEmpty()) {
                sb.append("- Ultimo compromisso que ficou guardado: ").append(guardado);
                String quando = store.getNextEventWhen();
                if (quando != null && !quando.isEmpty()) {
                    sb.append(", ").append(quando);
                }
                sb.append("\n");
            }
        }

        sb.append("\nCOMO USAR ESTES DADOS:\n")
          .append("- Ao falar de agenda, cite os compromissos listados acima, com dia e horario.\n")
          .append("- Compromissos marcados como 'dia todo' ocupam o dia inteiro: ")
          .append("nunca diga que ja passaram.\n")
          .append("- Se o usuario perguntar o que tem na agenda de hoje, filtre os que sao de hoje.\n")
          .append("- Se algum dado estiver como 'nao autorizado' ou 'nao consultado', ")
          .append("diga isso com delicadeza e explique o caminho correto dentro do Super MiMo.\n");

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
