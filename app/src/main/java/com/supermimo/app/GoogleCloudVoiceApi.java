package com.supermimo.app;

import android.util.Base64;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Voz masculina natural do Google Cloud Text-to-Speech.
 * Vozes neurais em portugues do Brasil: pt-BR-Neural2-B e pt-BR-Wavenet-B.
 * 1 milhao de caracteres gratis por mes.
 */
public class GoogleCloudVoiceApi {

    public interface VoiceListener {
        void onSuccess(byte[] audioBytes);
        void onError(String error);
    }

    private static final String ENDPOINT = "https://texttospeech.googleapis.com/v1/text:synthesize?key=";

    /**
     * Gera a voz masculina natural do Google para o texto informado.
     */
    public void synthesize(String apiKey, String text, String voiceName, VoiceListener listener) {
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                JSONObject input = new JSONObject();
                input.put("text", text);

                JSONObject voice = new JSONObject();
                voice.put("languageCode", "pt-BR");
                voice.put("name", voiceName); // "pt-BR-Neural2-B" ou "pt-BR-Wavenet-B"

                JSONObject audioConfig = new JSONObject();
                audioConfig.put("audioEncoding", "MP3");

                JSONObject body = new JSONObject();
                body.put("input", input);
                body.put("voice", voice);
                body.put("audioConfig", audioConfig);

                conn = (HttpURLConnection) new URL(ENDPOINT + apiKey.trim()).openConnection();
                conn.setRequestMethod("POST");
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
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
                    listener.onError("Erro na voz Google Cloud (" + code + "): " + resp);
                    return;
                }

                JSONObject json = new JSONObject(resp.toString());
                String b64 = json.getString("audioContent");
                byte[] bytes = Base64.decode(b64, Base64.DEFAULT);

                listener.onSuccess(bytes);

            } catch (Exception e) {
                listener.onError("Falha na voz do Google Cloud: " + e.getMessage());
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }).start();
    }
}
