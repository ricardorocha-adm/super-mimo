package com.supermimo.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Super MiMo — Copia de seguranca automatica.
 *
 * Guarda uma foto de tudo que e importante em um arquivo separado,
 * para o caso de alguma leitura falhar ou algo ser apagado por engano.
 *
 * Nada sai do celular. A copia fica guardada apenas no aparelho.
 */
public class BackupHelper {

    private static final String PREFS_DADOS = "super_mimo";
    private static final String PREFS_ESPACOS = "super_mimo_spaces";
    private static final String PREFS_BACKUP = "super_mimo_backup";

    private static final String KEY_FOTO = "foto_atual";
    private static final String KEY_FOTO_ANTIGA = "foto_anterior";
    private static final String KEY_QUANDO = "quando_backup";
    private static final String KEY_TOTAL_MSGS = "total_mensagens";
    private static final String KEY_TOTAL_ESPACOS = "total_espacos";

    private static boolean jaFezNestaSessao = false;

    private BackupHelper() {
    }

    // ==================== FAZER A COPIA ====================

    /** Chamado na abertura do app. Faz uma copia por sessao. */
    public static synchronized void backupDaSessao(Context context) {
        if (jaFezNestaSessao) {
            return;
        }
        jaFezNestaSessao = true;
        fazerBackup(context);
    }

    /** Faz uma copia de seguranca agora mesmo. */
    public static synchronized void fazerBackup(Context context) {
        try {
            Context app = context.getApplicationContext();

            SharedPreferences dados = app.getSharedPreferences(PREFS_DADOS, Context.MODE_PRIVATE);
            SharedPreferences espacos = app.getSharedPreferences(PREFS_ESPACOS, Context.MODE_PRIVATE);
            SharedPreferences backup = app.getSharedPreferences(PREFS_BACKUP, Context.MODE_PRIVATE);

            JSONObject foto = new JSONObject();

            // ---- dados pessoais e de voz ----
            foto.put("api_key", dados.getString("api_key", ""));
            foto.put("profile", dados.getString("profile", ""));
            foto.put("memory", dados.getString("memory", ""));
            foto.put("gcloud_key", dados.getString("gcloud_key", ""));
            foto.put("gcloud_voice", dados.getString("gcloud_voice", ""));
            foto.put("voice_mode", dados.getString("voice_mode", "google"));
            foto.put("voice_id", dados.getString("voice_id", ""));
            foto.put("google_male_voice", dados.getBoolean("google_male_voice", true));
            foto.put("sound_on", dados.getBoolean("sound_on", true));
            foto.put("place", dados.getString("place", ""));

            // ---- conversas de todos os espacos ----
            JSONObject conversas = new JSONObject();
            int totalMsgs = 0;

            for (String chave : dados.getAll().keySet()) {
                if (chave == null) {
                    continue;
                }
                if (chave.startsWith("chat_") && !chave.endsWith("_bak")) {
                    String valor = dados.getString(chave, "");
                    conversas.put(chave, valor == null ? "" : valor);
                    totalMsgs += contarNaConversa(valor);
                }
            }
            foto.put("conversas", conversas);

            // ---- espacos ----
            String listaEspacos = espacos.getString("espacos", "");
            foto.put("espacos", listaEspacos == null ? "" : listaEspacos);
            foto.put("espaco_ativo", espacos.getString("espaco_ativo", Space.ID_HUB));

            String novaFoto = foto.toString();
            String fotoAtual = backup.getString(KEY_FOTO, "");

            SharedPreferences.Editor ed = backup.edit();

            // Guarda a copia anterior, para o caso de a nova vir estragada.
            if (fotoAtual != null && !fotoAtual.isEmpty() && !fotoAtual.equals(novaFoto)) {
                ed.putString(KEY_FOTO_ANTIGA, fotoAtual);
            }

            ed.putString(KEY_FOTO, novaFoto);
            ed.putString(KEY_QUANDO, String.valueOf(System.currentTimeMillis()));
            ed.putInt(KEY_TOTAL_MSGS, totalMsgs);
            ed.putInt(KEY_TOTAL_ESPACOS, contarEspacosNaLista(listaEspacos));
            ed.commit();

        } catch (Exception ignored) {
        }
    }

    // ==================== INFORMACOES ====================

    /** Existe alguma copia guardada? */
    public static synchronized boolean temBackup(Context context) {
        try {
            SharedPreferences backup = context.getApplicationContext()
                    .getSharedPreferences(PREFS_BACKUP, Context.MODE_PRIVATE);
            String foto = backup.getString(KEY_FOTO, "");
            return foto != null && !foto.isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    /** Data e hora da ultima copia, pronta para mostrar na tela. */
    public static synchronized String dataDoBackup(Context context) {
        try {
            SharedPreferences backup = context.getApplicationContext()
                    .getSharedPreferences(PREFS_BACKUP, Context.MODE_PRIVATE);

            long quando = 0L;
            try {
                quando = Long.parseLong(backup.getString(KEY_QUANDO, "0"));
            } catch (Exception ignored) {
            }

            if (quando <= 0L) {
                return "nenhuma cópia ainda";
            }

            SimpleDateFormat fmt = new SimpleDateFormat("dd/MM 'às' HH:mm", new Locale("pt", "BR"));
            return fmt.format(new Date(quando));

        } catch (Exception e) {
            return "nenhuma cópia ainda";
        }
    }

    /** Quantas mensagens existem na copia guardada. */
    public static synchronized int mensagensNoBackup(Context context) {
        try {
            SharedPreferences backup = context.getApplicationContext()
                    .getSharedPreferences(PREFS_BACKUP, Context.MODE_PRIVATE);
            return backup.getInt(KEY_TOTAL_MSGS, 0);
        } catch (Exception e) {
            return 0;
        }
    }

    /** Quantos espacos existem na copia guardada. */
    public static synchronized int espacosNoBackup(Context context) {
        try {
            SharedPreferences backup = context.getApplicationContext()
                    .getSharedPreferences(PREFS_BACKUP, Context.MODE_PRIVATE);
            return backup.getInt(KEY_TOTAL_ESPACOS, 0);
        } catch (Exception e) {
            return 0;
        }
    }

    // ==================== RESTAURAR ====================

    /**
     * Restaura apenas o que estiver vazio hoje.
     * Nunca apaga nada que ja esteja bom. E a restauracao segura.
     */
    public static synchronized boolean restaurarSeguro(Context context) {
        return restaurar(context, false);
    }

    /**
     * Restaura tudo o que estiver na copia, mesmo por cima do que existe hoje.
     * Use apenas quando o usuario pedir explicitamente.
     */
    public static synchronized boolean restaurarTudo(Context context) {
        return restaurar(context, true);
    }

    private static boolean restaurar(Context context, boolean forcar) {
        try {
            Context app = context.getApplicationContext();

            SharedPreferences dados = app.getSharedPreferences(PREFS_DADOS, Context.MODE_PRIVATE);
            SharedPreferences espacos = app.getSharedPreferences(PREFS_ESPACOS, Context.MODE_PRIVATE);
            SharedPreferences backup = app.getSharedPreferences(PREFS_BACKUP, Context.MODE_PRIVATE);

            String texto = backup.getString(KEY_FOTO, "");
            if (texto == null || texto.isEmpty()) {
                return false;
            }

            JSONObject foto = new JSONObject(texto);
            SharedPreferences.Editor edDados = dados.edit();

            restaurarTexto(edDados, dados, foto, "api_key", forcar);
            restaurarTexto(edDados, dados, foto, "profile", forcar);
            restaurarTexto(edDados, dados, foto, "memory", forcar);
            restaurarTexto(edDados, dados, foto, "gcloud_key", forcar);
            restaurarTexto(edDados, dados, foto, "gcloud_voice", forcar);
            restaurarTexto(edDados, dados, foto, "voice_id", forcar);
            restaurarTexto(edDados, dados, foto, "place", forcar);

            if (forcar || !dados.contains("voice_mode")) {
                edDados.putString("voice_mode", foto.optString("voice_mode", "google"));
            }
            if (forcar || !dados.contains("google_male_voice")) {
                edDados.putBoolean("google_male_voice", foto.optBoolean("google_male_voice", true));
            }
            if (forcar || !dados.contains("sound_on")) {
                edDados.putBoolean("sound_on", foto.optBoolean("sound_on", true));
            }

            // ---- conversas ----
            JSONObject conversas = foto.optJSONObject("conversas");
            if (conversas != null) {
                java.util.Iterator<String> chaves = conversas.keys();
                while (chaves.hasNext()) {
                    String chave = chaves.next();
                    String valor = conversas.optString(chave, "");
                    if (valor == null || valor.isEmpty()) {
                        continue;
                    }
                    String atual = dados.getString(chave, "");
                    boolean atualVazio = (atual == null || atual.isEmpty() || atual.equals("[]"));
                    if (forcar || atualVazio) {
                        edDados.putString(chave, valor);
                    }
                }
            }

            edDados.commit();

            // ---- espacos ----
            String listaBackup = foto.optString("espacos", "");
            if (listaBackup != null && !listaBackup.isEmpty()) {
                String listaAtual = espacos.getString("espacos", "");
                boolean atualVazio = (listaAtual == null || listaAtual.isEmpty());
                if (forcar || atualVazio) {
                    SharedPreferences.Editor edEspacos = espacos.edit();
                    edEspacos.putString("espacos", listaBackup);
                    edEspacos.putString("espaco_ativo",
                            foto.optString("espaco_ativo", Space.ID_HUB));
                    edEspacos.commit();
                    SpaceStore.recarregar(app);
                }
            }

            return true;

        } catch (Exception e) {
            return false;
        }
    }

    private static void restaurarTexto(SharedPreferences.Editor ed,
                                       SharedPreferences dados,
                                       JSONObject foto,
                                       String chave,
                                       boolean forcar) {
        String valor = foto.optString(chave, "");
        if (valor == null || valor.isEmpty()) {
            return;
        }
        String atual = dados.getString(chave, "");
        boolean atualVazio = (atual == null || atual.isEmpty());
        if (forcar || atualVazio) {
            ed.putString(chave, valor);
        }
    }

    // ==================== CONTAGENS ====================

    private static int contarNaConversa(String json) {
        try {
            if (json == null || json.isEmpty()) {
                return 0;
            }
            return new org.json.JSONArray(json).length();
        } catch (Exception e) {
            return 0;
        }
    }

    private static int contarEspacosNaLista(String json) {
        try {
            if (json == null || json.isEmpty()) {
                return 0;
            }
            return new org.json.JSONArray(json).length();
        } catch (Exception e) {
            return 0;
        }
    }
}
