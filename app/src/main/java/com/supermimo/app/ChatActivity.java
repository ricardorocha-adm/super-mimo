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
 * Novidade: agora o MiMo recebe o CONTEXTO REAL do celular — cidade,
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
        updateSoundIconServer is busy. Wait a minute or two and try again.
