package com.supermimo.app;

import android.content.Intent;
import android.graphics.Rect;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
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
 *
 * Cada espaco tem a propria conversa. O seletor no topo mostra o espaco
 * aberto e permite trocar na hora, centralizado na tela.
 *
 * Versao 5.7:
 * - Cabecalho limpo: o sinal de conexao aparece uma unica vez, na bolinha
 *   do avatar. O texto "Conectado • Ativo" foi removido por ser redundante.
 * - O seletor de espaco fica centralizado na tela.
 * - O teclado nunca cobre a caixa de escrever.
 */
public class ChatActivity extends AppCompatActivity {

    private MemoryStore store;
    private SpaceStore spaceStore;
    private MiMoApi api;
    private MiMoVoiceApi voiceApi;
    private GoogleCloudVoiceApi googleCloudVoice;
    private ChatAdapter adapter;

    private RecyclerView chatList;
    private EditText edtMessage;
    private TextView txtTyping;
    private TextView txtSpaceIcon, txtSpaceName;
    private View viewChatDot, btnSpacePicker;
    private ImageView btnSoundToggle, btnSend;

    private TextToSpeech tts;
    private MediaPlayer mediaPlayer;
    private boolean ttsReady = false, waiting = false, avisoVozMostrado = false;

    private ActivityResultLauncher<Intent> speechLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat);

        store = new MemoryStore(this);
        spaceStore = SpaceStore.get(this);
        api = new MiMoApi();
        voiceApi = new MiMoVoiceApi();
        googleCloudVoice = new GoogleCloudVoiceApi();

        chatList = findViewById(R.id.chatList);
        edtMessage = findViewById(R.id.edtMessage);
        txtTyping = findViewById(R.id.txtTyping);
        txtSpaceIcon = findViewById(R.id.txtSpaceIcon);
        txtSpaceName = findViewById(R.id.txtSpaceName);
        viewChatDot = findViewById(R.id.viewChatDot);
        btnSpacePicker = findViewById(R.id.btnSpacePicker);
        btnSoundToggle = findViewById(R.id.btnSoundToggle);
        btnSend = findViewById(R.id.btnSend);

        View navBar = findViewById(R.id.navBar);
        View composerArea = findViewById(R.id.composerArea);
        View chatRoot = findViewById(R.id.chatRoot);

        // Teclado e barra de status:
        // no Android 11+, medimos o teclado de verdade e aplicamos o espaco
        // exato no fundo do layout. Assim a caixa de escrever sempre aparece
        // acima do teclado, e o cabecalho fica abaixo da barra do sistema.
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            getWindow().setSoftInputMode(
                    android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
            getWindow().setDecorFitsSystemWindows(false);

            chatRoot.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets barras = insets.getInsets(
                        android.view.WindowInsets.Type.systemBars());
                android.graphics.Insets teclado = insets.getInsets(
                        android.view.WindowInsets.Type.ime());
                boolean tecladoAberto = insets.isVisible(
                        android.view.WindowInsets.Type.ime());

                view.setPadding(barras.left, barras.top, barras.right,
                        Math.max(barras.bottom, teclado.bottom));

                // Enquanto digita, o menu inferior sai para dar espaco ao texto.
                if (navBar != null) {
                    navBar.setVisibility(tecladoAberto ? View.GONE : View.VISIBLE);
                }
                if (tecladoAberto) {
                    chatList.post(this::scrollToBottom);
                }
                return insets;
            });
            chatRoot.requestApplyInsets();
        } else {
            getWindow().setSoftInputMode(
                    android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }

        // Se veio um espaco escolhido, ele passa a ser o ativo.
        String espacoPedido = getIntent().getStringExtra(SpacesActivity.EXTRA_ABRIR_ESPACO);
        if (espacoPedido != null && !espacoPedido.isEmpty()) {
            spaceStore.setAtivo(espacoPedido);
        }

        updateStatus();
        updateSoundIcon();
        configurarBotaoEnviar();

        adapter = new ChatAdapter();
        LinearLayoutManager lm = new LinearLayoutManager(this);
        lm.setStackFromEnd(true);
        chatList.setLayoutManager(lm);
        chatList.setAdapter(adapter);
        adapter.setOnAvatarClick(this::speakLastAnswer);

        carregarConversaDoEspacoAtivo();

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

        if (navBar != null) {
            new NavBarHelper(this, navBar, NavBarHelper.TAB_MIMO);
        }

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        btnSoundToggle.setOnClickListener(v -> toggleSound());
        findViewById(R.id.btnChatSearch).setOnClickListener(v ->
                startActivity(new Intent(this, SearchActivity.class)));
        findViewById(R.id.btnChatSettings).setOnClickListener(v -> showChatSettings());
        btnSend.setOnClickListener(v -> sendMessage());
        findViewById(R.id.btnMic).setOnClickListener(v -> startVoiceInput());
        findViewById(R.id.btnLive).setOnClickListener(v -> Toast.makeText(this,
                "Conversa por voz ao vivo chega no próximo pacote", Toast.LENGTH_SHORT).show());
        findViewById(R.id.btnPlus).setOnClickListener(v -> showPlusMenu());

        if (btnSpacePicker != null) {
            btnSpacePicker.setOnClickListener(v -> abrirSeletorDeEspacos());
        }

        // Quando o campo ganha foco, garante que a caixa de escrever fique visivel.
        edtMessage.setOnFocusChangeListener((view, temFoco) -> {
            if (temFoco && composerArea != null) {
                composerArea.postDelayed(() -> {
                    composerArea.requestRectangleOnScreen(
                            new Rect(0, 0, composerArea.getWidth(), composerArea.getHeight()),
                            true);
                    scrollToBottom();
                }, 200);
            }
        });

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
        if (savedInstanceState == null && prompt != null && !prompt.isEmpty()) {
            getIntent().removeExtra(MainActivity.EXTRA_PROMPT);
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
        atualizarSeletorDeEspaco();
        atualizarEstadoDoEnviar();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String espacoPedido = intent.getStringExtra(SpacesActivity.EXTRA_ABRIR_ESPACO);
        if (espacoPedido != null && !espacoPedido.isEmpty()) {
            spaceStore.setAtivo(espacoPedido);
            carregarConversaDoEspacoAtivo();
        }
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

    // ==================== BOTAO DE ENVIAR ====================

    /** Faz o botao de enviar acender quando existe texto e apagar quando nao existe. */
    private void configurarBotaoEnviar() {
        try {
            edtMessage.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    atualizarEstadoDoEnviar();
                }

                @Override
                public void afterTextChanged(Editable s) {
                }
            });

            atualizarEstadoDoEnviar();
        } catch (Exception ignored) {
        }
    }

    /** Acende ou apaga o circulo do botao de enviar. */
    private void atualizarEstadoDoEnviar() {
        try {
            if (btnSend == null || edtMessage == null) {
                return;
            }

            boolean temTexto = edtMessage.getText() != null
                    && !edtMessage.getText().toString().trim().isEmpty();

            if (temTexto) {
                btnSend.setBackgroundResource(R.drawable.bg_send_enabled);
                btnSend.setAlpha(1.0f);
                btnSend.setEnabled(true);
            } else {
                btnSend.setBackgroundResource(R.drawable.bg_send_disabled);
                btnSend.setAlpha(0.85f);
                btnSend.setEnabled(true);
            }
        } catch (Exception ignored) {
        }
    }

    // ==================== ESPACOS ====================

    /** Atualiza o seletor do topo com o espaco aberto. */
    private void atualizarSeletorDeEspaco() {
        try {
            Space espaco = spaceStore.ativo();

            if (txtSpaceIcon != null) {
                txtSpaceIcon.setText(espaco.ehHub() ? "📥" : espaco.icone);
            }
            if (txtSpaceName != null) {
                txtSpaceName.setText(espaco.nome);
            }
        } catch (Exception ignored) {
        }
    }

    /** Carrega na tela a conversa do espaco aberto. */
    private void carregarConversaDoEspacoAtivo() {
        try {
            atualizarSeletorDeEspaco();
            adapter.setMessages(store.loadChat());
            if (adapter.getMessages().isEmpty()) {
                addWelcomeMessage();
            }
            scrollToBottom();
        } catch (Exception ignored) {
        }
    }

    /** Abre o seletor para trocar de espaco. */
    private void abrirSeletorDeEspacos() {
        SpaceDialogHelper.mostrar(this,
                espaco -> {
                    if (espaco == null) {
                        return;
                    }
                    if (espaco.id.equals(spaceStore.idAtivo())) {
                        return;
                    }
                    spaceStore.setAtivo(espaco.id);
                    stopSpeaking();
                    edtMessage.setText("");
                    carregarConversaDoEspacoAtivo();
                    Toast.makeText(this, "Espaço: " + espaco.nome, Toast.LENGTH_SHORT).show();
                },
                () -> startActivity(new Intent(this, SpaceEditActivity.class))
        );
    }

    // ==================== STATUS ====================

    /**
     * O sinal de conexao aparece uma unica vez, na bolinha do avatar.
     * Verde quando ha internet, cinza quando nao ha.
     */
    private void updateStatus() {
        try {
            boolean online = isOnline();
            if (viewChatDot != null) {
                viewChatDot.setBackgroundResource(
                        online ? R.drawable.bg_dot_green : R.drawable.bg_dot_gray);
            }
        } catch (Exception ignored) {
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
            btnSoundToggle.setImageResource(R.drawable.ic_sound_on);
            btnSoundToggle.setAlpha(1.0f);
        } else {
            btnSoundToggle.setImageResource(R.drawable.ic_sound_off);
            btnSoundToggle.setAlpha(0.75f);
        }
    }

    // ==================== COMPLEMENTOS ====================

    private void showChatSettings() {
        String[] options = {
                "Perfil e ajustes do MiMo",
                "Trocar de espaço",
                "Definir como assistente do celular",
                "Permissões do celular",
                "Radar MiMo",
                "Limpar conversa deste espaço"
        };

        DialogHelper.mostrar(this)
                .icone(R.drawable.ic_profile)
                .titulo("Ajustes da conversa")
                .lista(options, which -> {
                    if (which == 0) {
                        startActivity(new Intent(this, SettingsActivity.class));
                    } else if (which == 1) {
                        abrirSeletorDeEspacos();
                    } else if (which == 2) {
                        AssistantHelper.requestAssistantRole(this);
                    } else if (which == 3) {
                        showPermissionsDialog();
                    } else if (which == 4) {
                        edtMessage.setText("Como está meu Radar?");
                        sendMessage();
                    } else {
                        confirmClearChat();
                    }
                })
                .negativo("Fechar", null)
                .exibir();
    }

    private void showPermissionsDialog() {
        boolean temLocal = LocationHelper.temPermissao(this);
        boolean temAgenda = AgendaHelper.temPermissao(this);
        boolean temRadar = NotificationHelper.temPermissao(this);

        String mensagem = "Localização: " + (temLocal ? "autorizada" : "não autorizada")
                + "\nAgenda: " + (temAgenda ? "autorizada" : "não autorizada")
                + "\nRadar MiMo: " + (temRadar ? "ligado" : "desligado")
                + "\n\nEssas permissões servem para o MiMo saber onde você está, "
                + "como está o tempo aí, quais são os seus compromissos e o que "
                + "chegou de importante no celular. Tudo fica guardado apenas no seu aparelho.";

        DialogHelper.mostrar(this)
                .icone(R.drawable.ic_pin)
                .titulo("Permissões do celular")
                .mensagem(mensagem)
                .positivo("Autorizar agora", () -> {
                    ArrayList<String> faltando = new ArrayList<>();
                    if (!temLocal) {
                        faltando.add(android.Manifest.permission.ACCESS_FINE_LOCATION);
                        faltando.add(android.Manifest.permission.ACCESS_COARSE_LOCATION);
                    }
                    if (!temAgenda) {
                        faltando.add(android.Manifest.permission.READ_CALENDAR);
                    }
                    if (faltando.isEmpty()) {
                        if (!temRadar) {
                            edtMessage.setText("Como está meu Radar?");
                            sendMessage();
                        } else {
                            Toast.makeText(this, "Tudo autorizado por aqui.", Toast.LENGTH_SHORT).show();
                        }
                    } else {
                        androidx.core.app.ActivityCompat.requestPermissions(this,
                                faltando.toArray(new String[0]), 1301);
                    }
                })
                .negativo("Fechar", null)
                .exibir();
    }

    private void confirmClearChat() {
        final Space espaco = spaceStore.ativo();

        DialogHelper.mostrar(this)
                .icone(R.drawable.ic_history)
                .titulo("Limpar conversa")
                .mensagem("Isso apaga o histórico do espaço \"" + espaco.nome + "\".\n\n"
                        + "Os outros espaços não serão afetados. Deseja continuar?")
                .positivo("Limpar", () -> {
                    store.limparConversaAtiva();
                    adapter.setMessages(new ArrayList<>());
                    addWelcomeMessage();
                    scrollToBottom();
                })
                .negativo("Cancelar", null)
                .exibir();
    }

    private void showPlusMenu() {
        String[] options = {"Câmera (chega em breve)", "Anexar arquivo (chega em breve)"};

        DialogHelper.mostrar(this)
                .icone(R.drawable.ic_plus_circle)
                .titulo("Adicionar")
                .lista(options, which ->
                        Toast.makeText(this, options[which], Toast.LENGTH_SHORT).show())
                .negativo("Fechar", null)
                .exibir();
    }

    // ==================== CONVERSA ====================

    private void addWelcomeMessage() {
        String name = extractName();
        Space espaco = spaceStore.ativo();

        StringBuilder welcome = new StringBuilder();
        welcome.append("Olá").append(name.isEmpty() ? "!" : ", " + name + "!");

        if (espaco.ehHub()) {
            welcome.append(" Eu sou o MiMo, seu assistente pessoal.\n\n")
                   .append("Este é o MiMo Hub, a sua caixa de entrada: tudo chega por aqui. ")
                   .append("Se quiser separar os assuntos, crie espaços como Trabalho ou Viagens ")
                   .append("e cada um guarda a própria conversa.\n\n")
                   .append("Eu sei que horas são aí, como está o tempo, onde você está e o que vem ")
                   .append("pela frente na sua agenda. Se o Radar MiMo estiver ligado, eu também ")
                   .append("resumo suas notificações.");
        } else {
            welcome.append(" Estamos no espaço ").append(espaco.icone).append(" ")
                   .append(espaco.nome).append(".\n\n");
            if (espaco.descricao != null && !espaco.descricao.isEmpty()) {
                welcome.append("Aqui é o lugar de ").append(espaco.descricao).append(". ");
            }
            welcome.append("Tudo que conversarmos por aqui fica guardado só neste espaço, ")
                   .append("sem misturar com os outros. Pode mandar!");
        }

        adapter.addMessage(new MemoryStore.ChatMessage("assistant", welcome.toString()));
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

        // Comandos do Radar MiMo: o proprio app resolve, na hora.
        String respostaRadar = entenderComandoDoRadar(text);
        if (respostaRadar != null) {
            responderNaHora(respostaRadar);
            return;
        }

        // Data, hora e fuso: o proprio app responde, com o relogio do celular.
        TimeHelper.Tipo tipo = TimeHelper.identificar(text);
        if (tipo != TimeHelper.Tipo.NENHUM) {
            responderNaHora(TimeHelper.responder(tipo, extractName()));
            return;
        }

        waiting = true;
        txtTyping.setVisibility(View.VISIBLE);
        scrollToBottom();

        atualizarClima(() -> enviarParaIA());
    }

    /** Resposta imediata, sem IA: usada para comandos e dados de relogio. */
    private void responderNaHora(String resposta) {
        if (resposta == null || resposta.isEmpty()) {
            return;
        }
        waiting = true;
        txtTyping.setVisibility(View.VISIBLE);
        scrollToBottom();

        edtMessage.postDelayed(() -> {
            waiting = false;
            txtTyping.setVisibility(View.GONE);
            adapter.addMessage(new MemoryStore.ChatMessage("assistant", resposta));
            store.saveChat(adapter.getMessages());
            scrollToBottom();
            speak(resposta);
            focusInput(true);
        }, 450);
    }

    // ==================== COMANDOS DO RADAR MIMO ====================

    private String entenderComandoDoRadar(String texto) {
        if (texto == null) {
            return null;
        }

        String t = texto.toLowerCase(new Locale("pt", "BR"));
        t = java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");

        boolean falaDeRadar = t.contains("radar")
                || t.contains("notifica")
                || t.contains("sistema");

        if (!falaDeRadar) {
            return null;
        }

        String nome = extractName();
        String virgula = nome.isEmpty() ? "" : ", " + nome;

        // ----- Limpar o Radar -----
        if ((t.contains("limp") || t.contains("apag") || t.contains("zer"))
                && (t.contains("radar") || t.contains("notifica"))) {
            if (!NotificationHelper.temPermissao(this)) {
                return "O Radar MiMo ainda está desligado" + virgula
                        + ". Abra o painel inicial e toque no cartão Radar MiMo para ativar.";
            }
            NotificationHelper.limparTudo(this);
            return "Pronto" + virgula + ". Limpei o Radar — nenhuma notificação guardada agora.";
        }

        // ----- Ignorar notificacoes do sistema -----
        boolean falaDeSistema = t.contains("sistema");
        boolean querIgnorar = t.contains("ignor") || t.contains("deslig")
                || t.contains("para de") || t.contains("pare de")
                || t.contains("nao quero") || t.contains("tira") || t.contains("remove");

        if (falaDeSistema && querIgnorar) {
            NotificationHelper.setIncluirSistema(this, false);
            NotificationHelper.limparSistema(this);
            return "Certo" + virgula + ". Não vou mais guardar as notificações do sistema. "
                    + "Se mudar de ideia, é só me pedir para voltar a guardá-las.";
        }

        // ----- Voltar a guardar notificacoes do sistema -----
        boolean querIncluir = t.contains("volt") || t.contains("inclu")
                || t.contains("ativ") || t.contains("lig") || t.contains("guard");

        if (falaDeSistema && querIncluir) {
            NotificationHelper.setIncluirSistema(this, true);
            return "Feito" + virgula + ". As notificações do sistema voltaram para o Radar. "
                    + "Elas trazem atualizações, segurança, bateria e armazenamento.";
        }

        // ----- Estado do Radar -----
        if (t.contains("como esta") || t.contains("como está") || t.contains("status")
                || t.contains("situacao") || t.contains("situação")
                || t.contains("quantas") || t.contains("quantos")) {

            if (!NotificationHelper.temPermissao(this)) {
                return "O Radar MiMo está desligado" + virgula
                        + ". Para ligar, abra o painel inicial e toque no cartão Radar MiMo. "
                        + "É rapidinho e eu te guio.";
            }

            int total = NotificationHelper.contar(this);
            int sistema = NotificationHelper.contarSistema(this);
            int apps = NotificationHelper.contarApps(this);
            boolean incluir = NotificationHelper.incluirSistema(this);

            if (total == 0) {
                return "Seu Radar está ligado e atento" + virgula
                        + ". Ainda não chegou nenhuma notificação por aqui.";
            }

            StringBuilder sb = new StringBuilder();
            sb.append("Seu Radar está ligado, com ").append(total)
              .append(total == 1 ? " notificação" : " notificações");

            if (sistema > 0) {
                sb.append(" — ").append(sistema)
                  .append(sistema == 1 ? " delas é do sistema" : " delas são do sistema");
            }
            sb.append(". ");

            if (apps > 0) {
                sb.append("Vieram de ").append(apps)
                  .append(apps == 1 ? " aplicativo" : " aplicativos").append(". ");
            }

            sb.append(incluir
                    ? "As notificações do sistema estão incluídas."
                    : "As notificações do sistema estão ignoradas.");

            return sb.toString();
        }

        return null;
    }

    // ==================== ENVIO PARA A IA ====================

    private void enviarParaIA() {
        api.sendMessage(store.getApiKey(), buildPersonalityPrompt(), buildRealContext(),
                adapter.getMessages(), new MiMoApi.Listener() {
                    @Override
                    public void onSuccess(String answer) {
                        runOnUiThread(() -> {
                            String limpo = limparResposta(answer);
                            waiting = false;
                            txtTyping.setVisibility(View.GONE);
                            adapter.addMessage(new MemoryStore.ChatMessage("assistant", limpo));
                            store.saveChat(adapter.getMessages());
                            scrollToBottom();
                            speak(limpo);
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
                            store.saveChat(adapter.getMessages());
                            scrollToBottom();
                            focusInput(true);
                        });
                    }
                });
    }

    private void atualizarClima(Runnable pronto) {
        if (pronto == null) {
            return;
        }
        if (!LocationHelper.temPermissao(this) || !isOnline()) {
            pronto.run();
            return;
        }

        final boolean[] jaSeguiu = { false };
        final Runnable seguir = () -> {
            if (!jaSeguiu[0]) {
                jaSeguiu[0] = true;
                pronto.run();
            }
        };

        new Handler(Looper.getMainLooper()).postDelayed(seguir, 2500);

        LocationHelper.buscarLocalizacao(this, new LocationHelper.LocationListener() {
            @Override
            public void onLocation(double latitude, double longitude, String cidade) {
                store.setLastCoords(latitude, longitude);
                if (cidade != null && !cidade.isEmpty()) {
                    store.setPlace(cidade);
                }
                WeatherHelper.buscarClima(latitude, longitude, new WeatherHelper.WeatherListener() {
                    @Override
                    public void onWeather(String temperatura, String descricao) {
                        store.setWeather(temperatura, descricao);
                        seguir.run();
                    }

                    @Override
                    public void onError(String erro) {
                        seguir.run();
                    }
                });
            }

            @Override
            public void onError(String erro) {
                seguir.run();
            }
        });
    }

    private String limparResposta(String raw) {
        if (raw == null) {
            return "";
        }
        String texto = raw.replace("\r\n", "\n");

        String[] linhas = texto.split("\n");
        StringBuilder sb = new StringBuilder();
        for (String linha : linhas) {
            String t = linha.trim();
            if (t.equals("---") || t.equals("----") || t.equals("-----")
                    || t.equals("***") || t.equals("___") || t.startsWith("```")) {
                continue;
            }
            sb.append(linha).append("\n");
        }

        return removerEmojis(sb.toString()).trim();
    }

    private String removerEmojis(String texto) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < texto.length(); ) {
            int cp = texto.codePointAt(i);
            int n = Character.charCount(cp);
            if (!ehEmoji(cp)) {
                sb.appendCodePoint(cp);
            }
            i += n;
        }
        return sb.toString().replaceAll("[ \\t]+\\n", "\n").replaceAll("\\n{3,}", "\n\n");
    }

    private boolean ehEmoji(int cp) {
        return (cp >= 0x1F000 && cp <= 0x1FAFF)
                || (cp >= 0x2600 && cp <= 0x27BF)
                || (cp >= 0x1F1E6 && cp <= 0x1F1FF)
                || (cp >= 0x2B00 && cp <= 0x2BFF)
                || cp == 0xFE0F || cp == 0x200D || cp == 0x2049 || cp == 0x2122;
    }

    // ==================== PERSONALIDADE ====================

    private String buildPersonalityPrompt() {
        StringBuilder sb = new StringBuilder();
        sb.append("Seu nome e MiMo. Voce e o assistente pessoal do app Super MiMo, ")
          .append("criado para ser prestativo, elegante, direto e caloroso. ")
          .append("Responda sempre em portugues do Brasil, de forma clara e organizada. ")
          .append("Use **negrito** para destaques, titulos em linhas proprias e listas com hifen. ")
          .append("NUNCA use emojis de nenhum tipo nas respostas. ")
          .append("Nao use linhas separadoras como ---. ")
          .append("Seja breve quando a pergunta for simples, e completo quando o usuario pedir detalhes. ");

        sb.append("\n\nREGRAS SOBRE O APP SUPER MIMO (obrigatorias):\n")
          .append("- Nunca invente menus, botoes, telas, permissoes ou configuracoes que nao existam.\n")
          .append("- Se voce nao tiver uma informacao, diga apenas que ainda nao tem esse dado e sugira, ")
          .append("com delicadeza, abrir o painel inicial do app.\n")
          .append("- Nunca mande o usuario procurar algo que nao existe no Super MiMo.\n")
          .append("- Nunca diga que um compromisso 'ja passou' se ele consta na lista de proximos compromissos.\n")
          .append("- Nunca calcule ou informe datas e horarios por conta propria: use apenas os dados fornecidos.\n")
          .append("- O app tem espacos de conversa. O espaco principal chama-se MiMo Hub, ")
          .append("a caixa de entrada. O usuario pode criar outros espacos por assunto, ")
          .append("e cada espaco guarda a propria conversa.\n")
          .append("- Se o usuario perguntar em que espaco esta, use o dado informado abaixo.\n");

        sb.append("\nREGRAS SOBRE NOTIFICACOES (Radar MiMo):\n")
          .append("- Ao resumir notificacoes, agrupe por aplicativo e destaque o que parece importante ou urgente.\n")
          .append("- Notificacoes do sistema merecem atencao especial: atualizacoes, seguranca, bateria e armazenamento.\n")
          .append("- Codigos sensiveis ja chegam escondidos como ••••: nunca tente adivinha-los.\n")
          .append("- Se houver muitas notificacoes, faca um resumo curto e ofereca detalhar um aplicativo especifico.\n")
          .append("- Comente com naturalidade quando nao houver nada de relevante.\n");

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

    private String buildRealContext() {
        StringBuilder sb = new StringBuilder();

        String dataExtenso = "";
        String horaAgora = "";
        String fuso = TimeHelper.fusoCompleto();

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
          .append("lugar, agenda e notificacoes. Ignore qualquer outra nocao de data que voce tenha ")
          .append("internamente, e ignore datas que tenham aparecido em mensagens anteriores.\n\n");

        if (!dataExtenso.isEmpty()) {
            sb.append("- HOJE E: ").append(dataExtenso).append("\n");
        }
        if (!horaAgora.isEmpty()) {
            sb.append("- HORA ATUAL: ").append(horaAgora).append("\n");
        }

        if (fuso != null && !fuso.isEmpty()) {
            sb.append("- FUSO HORARIO REAL DO APARELHO: ").append(fuso).append("\n");
            String nomeFuso = TimeHelper.nomeDoFuso();
            if (nomeFuso != null && !nomeFuso.isEmpty()) {
                sb.append("- NOME DO FUSO: ").append(nomeFuso).append("\n");
            }
            if (TimeHelper.emHorarioDeVerao()) {
                sb.append("- HORARIO DE VERAO: ativo neste momento\n");
            }
        }

        sb.append("\nREGRA ABSOLUTA: nunca calcule datas, dias da semana ou horarios por conta propria. ")
          .append("Se precisar mencionar o dia de hoje ou a hora, copie exatamente os valores acima. ")
          .append("Dia da semana e data sempre andam juntos: nao troque um pelo outro.\n\n");

        // ----- Espaco atual -----
        try {
            Space espaco = spaceStore.ativo();
            sb.append("- ESPACO DE CONVERSA ATUAL: ").append(espaco.nome);
            if (espaco.descricao != null && !espaco.descricao.isEmpty()) {
                sb.append(" (").append(espaco.descricao).append(")");
            }
            sb.append("\n");

            if (espaco.ehHub()) {
                sb.append("  Este e o MiMo Hub, a caixa de entrada geral do usuario. ")
                  .append("Responda sobre qualquer assunto.\n");
            } else {
                sb.append("  Responda levando em conta o assunto deste espaco. ")
                  .append("Esta conversa e separada das demais.\n");
            }
            sb.append("\n");
        } catch (Exception ignored) {
        }

        String place = store.getPlace();
        if (!place.isEmpty()) {
            sb.append("- LOCALIZACAO ATUAL DO USUARIO: ").append(place).append("\n");
        } else {
            sb.append("- LOCALIZACAO: ainda nao autorizada pelo usuario\n");
        }

        String weather = store.getWeather();
        String weatherDesc = store.getWeatherDesc();
        if (!weather.isEmpty()) {
            sb.append("- CLIMA AGORA NESSE LOCAL: ").append(weather);
            if (weatherDesc != null && !weatherDesc.isEmpty()) {
                sb.append(", ").append(weatherDesc.toLowerCase(new Locale("pt", "BR")));
            }
            sb.append(" (dado verificado ha instantes)\n");
        } else {
            sb.append("- CLIMA: ainda nao consultado (basta abrir o painel inicial)\n");
        }

        sb.append("\n");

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

        sb.append("\n");

        if (NotificationHelper.temPermissao(this)) {
            List<NotificationHelper.Item> itens = NotificationHelper.listar(this);

            if (itens.isEmpty()) {
                sb.append("- NOTIFICACOES (Radar MiMo): o radar esta ligado, ")
                  .append("mas nenhuma notificacao chegou ainda\n");
            } else {
                sb.append("- NOTIFICACOES REAIS DO CELULAR (Radar MiMo, mais recentes primeiro):\n");
                sb.append(NotificationHelper.descreverParaIA(this, 12));
                sb.append("- Total de notificacoes guardadas: ").append(itens.size()).append("\n");
                sb.append("- Sendo do sistema: ")
                  .append(NotificationHelper.contarSistema(this)).append("\n");
                sb.append("- Aplicativo com mais notificacoes: ")
                  .append(NotificationHelper.appMaisAtivo(this)).append("\n");
                sb.append("- Codigos sensiveis ja foram escondidos como •••• por seguranca.\n");
            }
        } else {
            sb.append("- NOTIFICACOES: o Radar MiMo esta desligado. Se o usuario perguntar sobre ")
              .append("notificacoes, explique com simpatia que basta abrir o painel inicial e ")
              .append("tocar no cartao Radar MiMo para ligar.\n");
        }

        sb.append("\nCOMO USAR ESTES DADOS:\n")
          .append("- Ao falar de agenda, cite os compromissos listados acima, com dia e horario.\n")
          .append("- Compromissos marcados como 'dia todo' ocupam o dia inteiro: nunca diga que ja passaram.\n")
          .append("- Compromissos marcados como 'acontecendo agora' estao em andamento neste momento.\n")
          .append("- Se o usuario perguntar o que tem na agenda de hoje, filtre os que sao de hoje.\n")
          .append("- Use exatamente a temperatura informada acima, nunca um valor diferente.\n")
          .append("- Leve em conta o espaco de conversa atual ao responder.\n")
          .append("- Ao falar de notificacoes, cite os aplicativos e os assuntos reais listados acima.\n")
          .append("- De atencao especial as notificacoes do sistema, que podem ser importantes.\n");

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
