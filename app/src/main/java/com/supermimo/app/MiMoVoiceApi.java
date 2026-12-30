package com.supermimo.app;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Voz oficial do MiMo — sintese de voz na nuvem (mimo-v2.5-tts).
 * Retorna audio WAV em base64, natural e oficial da Xiaomi.
 */
public class MiMoVoiceApi {

    public interface VoiceListener {
        void onSuccess(byte[] audioBytes);
        void onError(String error);
    }

    private static final String ENDPOINT = "https://api.xiaomimimo.com/v1/chat/completions";

    /**
     * Gera a voz natural do MiMo para o texto informado.
     */
    public void synthesize(String apiKey, String text, VoiceListener listener) {
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                JSONObject body = new JSONObject();
                body.put("model", "mimo-v2.5-tts");

                JSONArray messages = new JSONArray();

                // Recado de estilo: tom caloroso e natural
                JSONObject style = new JSONObject();
                style.put("role", "user");
                style.put("content", "Fale em portugues do Brasil, com tom caloroso, natural e agradavel, "
                        + "como um assistente simpatico. Ritmo moderado, voz clara e suave.");
                messages.put(style);

                // O texto a ser falado vai na mensagem do assistente
                JSONObject content = new JSONObject();
                content.put("role", "assistant");
                content.put("content", text);
                messages.put(content);

                body.put("messages", messages);

                JSONObject audio = new JSONObject();
                audio.put("format", "wav");
                audio.put("voice", "mimo_default");
                body.put("audio", audio);

                conn = (HttpURLConnection) new URL(ENDPOINT).openConnection();
                conn.setRequestMethod("POST");
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setRequestProperty("api-key", apiKey);
                conn.setDoOutput(true);
                conn.setConnectTimeout(30000);
                conn.setReadTimeout(60000);

                OutputStream os = conn.getOutputStream();
                os.write(body.toString().getBytes(StandardCharsets.UTF_8));
                os.close();

                int code = conn.getResponseCode();
                StringBuilder resp = new StringBuilder();
                BufferedReader reader = new BufferedReader(new InputStreamReader(
                        code >= 400 ? conn.getErrorStream() : conn.getInputStream(),
                        StandardCharsets.UTF_8));
                String line;
                while ((line = reader.readLine()) != null) {
                    resp.append(line);
                }
                reader.close();

                if (code >= 400) {
                    listener.onError("Erro na voz (" + code + "): " + resp);
                    return;
                }

                JSONObject json = new JSONObject(resp.toString());
                JSONObject message = json.getJSONArray("choices")
                        .getJSONObject(0)
                        .getJSONObject("message");
                JSONObject audioObj = message.getJSONObject("audio");
                String b64 = audioObj.getString("data");
                byte[] bytes = Base64.decode(b64, Base64.DEFAULT);

                listener.onSuccess(bytes);

            } catch (Exception e) {
                listener.onError("Falha na voz do MiMo: " + e.getMessage());
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }).start();
    }
}
