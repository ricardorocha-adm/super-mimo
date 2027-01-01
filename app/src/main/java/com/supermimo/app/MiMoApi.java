package com.supermimo.app;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * O cerebro: conversa com o MiMo V2.6 pela API oficial da Xiaomi.
 * O provedor fica isolado aqui — trocar de IA no futuro e so mudar
 * a BASE_URL, o MODEL e o header de autenticacao.
 *
 * Ajustes importantes:
 *  - temperatura mais baixa: respostas simpaticas, porém sem invencao
 *  - os dados REAIS do celular (data, hora, fuso, local, clima e agenda)
 *    sao enviados em uma mensagem de sistema separada e obrigatoria
 */
public class MiMoApi {

    // ----- Configuracao do provedor (cerebro intercambiavel) -----
    private static final String BASE_URL = "https://api.xiaomimimo.com/v1/chat/completions";
    private static final String MODEL = "mimo-v2.6-flash";
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    private final OkHttpClient client;

    public interface Listener {
        void onSuccess(String answer);
        void onError(String error);
    }

    public MiMoApi() {
        client = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build();
    }

    /** Conversa simples, sem dados do aparelho (mantida por compatibilidade). */
    public void sendMessage(String apiKey,
                            String systemPrompt,
                            List<MemoryStore.ChatMessage> history,
                            Listener listener) {
        sendMessage(apiKey, systemPrompt, null, history, listener);
    }

    /**
     * Envia a conversa para o MiMo e devolve a resposta.
     *
     * @param systemPrompt personalidade, perfil e memorias do usuario
     * @param realContext  dados REAIS do celular agora (data, hora, fuso,
     *                     local, clima e agenda). Enviado em mensagem de
     *                     sistema propria, com prioridade maxima.
     */
    public void sendMessage(String apiKey,
                            String systemPrompt,
                            String realContext,
                            List<MemoryStore.ChatMessage> history,
                            Listener listener) {

        try {
            JSONArray messages = new JSONArray();

            // 1) Personalidade, perfil e memorias
            messages.put(new JSONObject()
                    .put("role", "system")
                    .put("content", systemPrompt));

            // 2) Dados reais do aparelho: mensagem separada e obrigatoria
            if (realContext != null && !realContext.trim().isEmpty()) {
                messages.put(new JSONObject()
                        .put("role", "system")
                        .put("content", realContext));
            }

            // 3) Historico da conversa (ultimas 20 mensagens para nao pesar)
            int start = Math.max(0, history.size() - 20);
            for (int i = start; i < history.size(); i++) {
                MemoryStore.ChatMessage m = history.get(i);
                messages.put(new JSONObject()
                        .put("role", m.role)
                        .put("content", m.text));
            }

            JSONObject body = new JSONObject();
            body.put("model", MODEL);
            body.put("messages", messages);
            body.put("max_completion_tokens", 2048);
            // Temperatura equilibrada: natural e simpatico, mas fiel aos fatos.
            body.put("temperature", 0.4);
            body.put("top_p", 0.9);

            Request request = new Request.Builder()
                    .url(BASE_URL)
                    .addHeader("api-key", apiKey)
                    .addHeader("Content-Type", "application/json")
                    .post(RequestBody.create(body.toString(), JSON))
                    .build();

            client.newCall(request).enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    listener.onError("Sem conexao com o MiMo. Verifique a internet.");
                }

                @Override
                public void onResponse(Call call, Response response) {
                    try {
                        String responseBody = "";
                        if (response.body() != null) {
                            try {
                                responseBody = response.body().string();
                            } catch (IOException e) {
                                listener.onError("Erro ao ler a resposta do MiMo.");
                                return;
                            }
                        }

                        if (!response.isSuccessful()) {
                            String error = "Erro " + response.code();
                            if (response.code() == 401) {
                                error = "Chave invalida. Confira nos Ajustes.";
                            } else if (response.code() == 402 || response.code() == 403) {
                                error = "Sem saldo ou permissao. Confira sua conta MiMo.";
                            } else if (response.code() == 429) {
                                error = "Muitas mensagens. Aguarde um instante.";
                            }
                            listener.onError(error);
                            return;
                        }

                        JSONObject json = new JSONObject(responseBody);
                        JSONArray choices = json.getJSONArray("choices");
                        JSONObject message = choices.getJSONObject(0).getJSONObject("message");
                        String answer = message.optString("content", "");

                        answer = limparResposta(answer);

                        if (answer.trim().isEmpty()) {
                            answer = "Nao consegui formular uma resposta. Pode repetir?";
                        }
                        listener.onSuccess(answer.trim());

                    } catch (JSONException e) {
                        listener.onError("Resposta inesperada do MiMo. Tente novamente.");
                    }
                }
            });

        } catch (JSONException e) {
            listener.onError("Erro ao montar a mensagem.");
        }
    }

    /**
     * Limpa restos de formatacao que a tela nao desenha, como linhas
     * separadoras "---" e cercas de codigo. O texto fica limpo e elegante.
     */
    private String limparResposta(String raw) {
        if (raw == null) {
            return "";
        }
        String texto = raw.replace("\r\n", "\n");

        String[] linhas = texto.split("\n");
        StringBuilder saida = new StringBuilder();

        for (String linha : linhas) {
            String t = linha.trim();

            // remove cercas de codigo e separadores de markdown
            if (t.equals("---") || t.equals("----") || t.equals("-----")
                    || t.equals("***") || t.equals("___")
                    || t.startsWith("```")) {
                continue;
            }

            saida.append(linha).append("\n");
        }

        return saida.toString().trim();
    }
}
