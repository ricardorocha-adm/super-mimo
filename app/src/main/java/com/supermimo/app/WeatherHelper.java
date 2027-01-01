package com.supermimo.app;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Busca o clima de verdade usando a Open-Meteo.
 * Servico gratuito, sem chave e sem cadastro.
 * Se algo falhar, avisamos a tela com carinho, sem travar nada.
 */
public class WeatherHelper {

    public interface WeatherListener {
        void onWeather(String temperatura, String descricao);
        void onError(String erro);
    }

    private static final ExecutorService executor = Executors.newSingleThreadExecutor();
    private static final Handler main = new Handler(Looper.getMainLooper());

    /**
     * Descobre o clima atual de uma coordenada.
     * @param latitude  latitude do aparelho
     * @param longitude longitude do aparelho
     */
    public static void buscarClima(double latitude, double longitude, WeatherListener listener) {
        executor.execute(() -> {
            try {
                String endereco = String.format(Locale.US,
                        "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                                + "&current=temperature_2m,weather_code&timezone=auto",
                        latitude, longitude);

                URL url = new URL(endereco);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);

                int codigo = conn.getResponseCode();
                if (codigo != 200) {
                    final String erro = "Clima indisponível (" + codigo + ")";
                    main.post(() -> listener.onError(erro));
                    return;
                }

                BufferedReader leitor = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder resposta = new StringBuilder();
                String linha;
                while ((linha = leitor.readLine()) != null) {
                    resposta.append(linha);
                }
                leitor.close();
                conn.disconnect();

                JSONObject json = new JSONObject(resposta.toString());
                JSONObject atual = json.getJSONObject("current");

                double temperatura = atual.getDouble("temperature_2m");
                int weatherCode = atual.optInt("weather_code", 0);

                String texto = Math.round(temperatura) + "°C";
                String descricao = descreverCodigo(weatherCode);

                main.post(() -> listener.onWeather(texto, descricao));
            } catch (Exception e) {
                final String erro = "Não consegui consultar o clima agora.";
                main.post(() -> listener.onError(erro));
            }
        });
    }

    /** Traduz o codigo de clima da Open-Meteo para portugues. */
    private static String descreverCodigo(int code) {
        if (code == 0) return "Céu limpo";
        if (code == 1) return "Predominantemente limpo";
        if (code == 2) return "Parcialmente nublado";
        if (code == 3) return "Nublado";
        if (code == 45 || code == 48) return "Nevoeiro";
        if (code == 51 || code == 53 || code == 55) return "Garoa";
        if (code == 56 || code == 57) return "Garoa congelante";
        if (code == 61) return "Chuva fraca";
        if (code == 63) return "Chuva";
        if (code == 65) return "Chuva forte";
        if (code == 66 || code == 67) return "Chuva congelante";
        if (code == 71) return "Neve fraca";
        if (code == 73) return "Neve";
        if (code == 75) return "Neve forte";
        if (code == 77) return "Grãos de neve";
        if (code == 80 || code == 81 || code == 82) return "Pancadas de chuva";
        if (code == 85 || code == 86) return "Pancadas de neve";
        if (code == 95) return "Trovoada";
        if (code == 96 || code == 99) return "Trovoada com granizo";
        return "Clima indefinido";
    }
}
