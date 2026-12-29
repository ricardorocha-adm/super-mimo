package com.supermimo.app;

import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Tela principal do Super MiMo: conversa, voz e ajustes.
 */
public class MainActivity extends AppCompatActivity {

    private MemoryStore store;
    private MiMoApi api;
    private ChatAdapter adapter;
    private RecyclerView chatList;
    private EditText edtMessage;
    private TextView txtTyping;
    private ImageButton btnSound;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private boolean waiting = false;

    private ActivityResultLauncher<Intent> speechLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        store = new MemoryStore(this);
        api = new MiMoApi();

        chatList = findViewById(R.id.chatList);
        edtMessage = findViewById(R.id.edtMessage);
        txtTyping = findViewById(R.id.txtTyping);
        btnSound = findViewById(R.id.btnSound);
        ImageButton btnSettings = findViewById(R.id.btnSettings);
        ImageButton btnSend = findViewById(R.id.btnSend);
        ImageButton btnMic = findViewById(R.id.btnMic);

        // ---------- Lista de conversa ----------
        adapter = new ChatAdapter();
        chatList.setLayoutManager(new LinearLayoutManager(this));
        chatList.setAdapter(adapter);

        // Carrega conversa anterior ou da boas-vindas
        adapter.setMessages(store.loadChat());
        if (adapter.getMessages().isEmpty()) {
            String welcome = "Ola! Eu sou o Super MiMo, seu assistente pessoal. "
                    + "Para comecar, toque na engrenagem la em cima e cole sua chave da API MiMo. "
                    + "Depois e so conversar comigo!";
            adapter.addMessage(new MemoryStore.ChatMessage("assistant", welcome));
            store.saveChat(adapter.getMessages());
        }
        scrollToBottom();

        // ---------- Voz (resposta falada) ----------
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int result = tts.setLanguage(new Locale("pt", "BR"));
                ttsReady = (result != TextToSpeech.LANG_MISSING_DATA
                        && result != TextToSpeech.LANG_NOT_SUPPORTED);
            }
        });

        // ---------- Botao de som (liga/desliga voz) ----------
        updateSoundIcon();
        btnSound.setOnClickListener(v -> {
            boolean newState = !store.isSoundOn();
            store.setSoundOn(newState);
            updateSoundIcon();
            if (!newState && ttsReady) {
                tts.stop();
            }
            Toast.makeText(this,
                    newState ? "Voz ativada 🔊" : "Voz desativada 🔇",
                    Toast.LENGTH_SHORT).show();
        });

        // ---------- Ajustes ----------
        btnSettings.setOnClickListener(v ->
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

        waiting = true;
        txtTyping.setVisibility(View.VISIBLE);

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
                        });
                    }

                    @Override
                    public void onError(String error) {
                        runOnUiThread(() -> {
                            waiting = false;
                            txtTyping.setVisibility(View.GONE);
                            adapter.addMessage(new MemoryStore.ChatMessage("assistant",
                                    "⚠️ " + error));
                            scrollToBottom();
                        });
                    }
                });
    }

    // ---------- Personalidade + perfil + memorias ----------
    private String buildSystemPrompt() {
        StringBuilder sb = new StringBuilder();
        sb.append("Voce e o Super MiMo, um assistente pessoal criado para ser ")
          .append("prestativo, elegante, direto e caloroso — no melhor estilo da Xiaomi. ")
          .append("Responda sempre em portugues do Brasil, de forma clara e objetiva. ")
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
        if (store.isSoundOn() && ttsReady && tts != null) {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "mimo_reply");
        }
    }

    private void updateSoundIcon() {
        if (store.isSoundOn()) {
            btnSound.setImageResource(android.R.drawable.ic_lock_silent_mode_off);
            btnSound.setAlpha(1.0f);
        } else {
            btnSound.setImageResource(android.R.drawable.ic_lock_silent_mode);
            btnSound.setAlpha(0.5f);
        }
    }

    // ---------- Entrada por voz ----------
    private void startVoiceInput() {
        try {
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR");
            intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Fale com o Super MiMo");
            speechLauncher.launch(intent);
        } catch (Exception e) {
            Toast.makeText(this,
                    "Reconhecimento de voz nao disponivel neste aparelho.",
                    Toast.LENGTH_LONG).show();
        }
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
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        super.onDestroy();
    }
}
