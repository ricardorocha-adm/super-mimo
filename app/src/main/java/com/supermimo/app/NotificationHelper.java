package com.supermimo.app;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.provider.Settings;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Radar MiMo: guarda, organiza e resume as notificacoes do celular.
 *
 * Privacidade em primeiro lugar:
 *  - tudo fica guardado apenas dentro do aparelho;
 *  - codigos de verificacao, senhas e numeros de cartao sao escondidos;
 *  - notificacoes permanentes do sistema sao ignoradas;
 *  - o usuario pode apagar tudo quando quiser.
 */
public class NotificationHelper {

    private static final String PREFS = "supermimo_radar";
    private static final String CHAVE_ITENS = "itens";
    private static final String CHAVE_ULTIMO = "ultimo_resumo";

    /** Limite de notificacoes guardadas ao mesmo tempo. */
    private static final int MAX_ITENS = 60;

    /** Uma notificacao capturada pelo Radar. */
    public static class Item {
        public String app = "";
        public String pacote = "";
        public String titulo = "";
        public String texto = "";
        public long quando = 0;
    }

    // ==================== PERMISSAO ====================

    /** O usuario ja liberou o acesso as notificacoes? */
    public static boolean temPermissao(Context context) {
        try {
            String habilitados = Settings.Secure.getString(
                    context.getContentResolver(), "enabled_notification_listeners");
            if (habilitados == null || habilitados.isEmpty()) {
                return false;
            }
            String meu = new ComponentName(context, MiMoNotificationListener.class)
                    .flattenToString();

            String[] partes = habilitados.split(":");
            for (String p : partes) {
                if (p.equalsIgnoreCase(meu)) {
                    return true;
                }
                // Alguns aparelhos guardam em formato abreviado.
                ComponentName cn = ComponentName.unflattenFromString(p);
                if (cn != null
                        && cn.getPackageName().equals(context.getPackageName())) {
                    return true;
                }
            }
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    /** Abre a tela do Android onde o usuario liga o acesso as notificacoes. */
    public static Intent abrirTelaDePermissao() {
        try {
            return new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS");
        } catch (Exception e) {
            return new Intent(Settings.ACTION_SETTINGS);
        }
    }

    // ==================== GUARDAR ====================

    /** Guarda uma notificacao nova, ja filtrada. */
    public static synchronized void guardar(Context context, String pacote,
                                            String nomeApp, String titulo, String texto) {
        try {
            if (context == null) {
                return;
            }
            if (TextUtils.isEmpty(titulo) && TextUtils.isEmpty(texto)) {
                return;
            }

            String t = limpar(titulo);
            String d = limpar(texto);
            String nome = nomeApp == null || nomeApp.trim().isEmpty()
                    ? nomeBonitoDoPacote(pacote) : nomeApp.trim();

            List<Item> itens = listar(context);

            // Evita repetir a mesma notificacao duas vezes seguidas.
            for (Item existente : itens) {
                if (existente.pacote.equals(pacote)
                        && existente.titulo.equals(t)
                        && existente.texto.equals(d)) {
                    existente.quando = System.currentTimeMillis();
                    salvarLista(context, itens);
                    return;
                }
            }

            Item novo = new Item();
            novo.app = nome;
            novo.pacote = pacote == null ? "" : pacote;
            novo.titulo = t;
            novo.texto = d;
            novo.quando = System.currentTimeMillis();

            itens.add(0, novo);

            while (itens.size() > MAX_ITENS) {
                itens.remove(itens.size() - 1);
            }

            salvarLista(context, itens);
        } catch (Exception ignored) {
        }
    }

    /** Le a lista guardada de notificacoes. */
    public static List<Item> listar(Context context) {
        List<Item> itens = new ArrayList<>();
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String bruto = prefs.getString(CHAVE_ITENS, "");
            if (bruto == null || bruto.isEmpty()) {
                return itens;
            }
            JSONArray arr = new JSONArray(bruto);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                Item it = new Item();
                it.app = o.optString("app", "");
                it.pacote = o.optString("pacote", "");
                it.titulo = o.optString("titulo", "");
                it.texto = o.optString("texto", "");
                it.quando = o.optLong("quando", 0);
                itens.add(it);
            }
        } catch (Exception ignored) {
        }
        return itens;
    }

    private static void salvarLista(Context context, List<Item> itens) {
        try {
            JSONArray arr = new JSONArray();
            for (Item it : itens) {
                JSONObject o = new JSONObject();
                o.put("app", it.app);
                o.put("pacote", it.pacote);
                o.put("titulo", it.titulo);
                o.put("texto", it.texto);
                o.put("quando", it.quando);
                arr.put(o);
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putString(CHAVE_ITENS, arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    /** Apaga tudo que o Radar guardou. */
    public static void limparTudo(Context context) {
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().remove(CHAVE_ITENS).remove(CHAVE_ULTIMO).apply();
        } catch (Exception ignored) {
        }
    }

    // ==================== RESUMOS ====================

    /** Quantas notificacoes o Radar esta guardando agora. */
    public static int contar(Context context) {
        return listar(context).size();
    }

    /** Quantas chegaram nas ultimas 24 horas. */
    public static int contarRecentes(Context context) {
        long limite = System.currentTimeMillis() - 86400000L;
        int total = 0;
        for (Item it : listar(context)) {
            if (it.quando >= limite) {
                total++;
            }
        }
        return total;
    }

    /** Quantos aplicativos diferentes apareceram. */
    public static int contarApps(Context context) {
        List<String> apps = new ArrayList<>();
        for (Item it : listar(context)) {
            String nome = it.app == null ? "" : it.app;
            if (!nome.isEmpty() && !contemIgnoreCase(apps, nome)) {
                apps.add(nome);
            }
        }
        return apps.size();
    }

    /** Texto curto para o cartao Radar MiMo no painel. */
    public static String resumoParaPainel(Context context) {
        if (!temPermissao(context)) {
            return "Toque para ativar e eu passo a vigiar suas notificações por aqui.";
        }

        int total = contar(context);
        if (total == 0) {
            return "Radar ligado • nenhuma notificação nova por enquanto";
        }

        int recentes = contarRecentes(context);
        int apps = contarApps(context);

        StringBuilder sb = new StringBuilder();
        sb.append(total).append(total == 1 ? " notificação guardada" : " notificações guardadas");
        if (recentes > 0 && recentes != total) {
            sb.append(" • ").append(recentes).append(" nas últimas 24 horas");
        }
        if (apps > 0) {
            sb.append(" • ").append(apps).append(apps == 1 ? " aplicativo" : " aplicativos");
        }
        return sb.toString();
    }

    /** Nome do aplicativo mais presente nas notificacoes. */
    public static String appMaisAtivo(Context context) {
        List<Item> itens = listar(context);
        if (itens.isEmpty()) {
            return "";
        }
        String campeao = "";
        int maior = 0;
        List<String> contados = new ArrayList<>();

        for (Item it : itens) {
            String nome = it.app == null ? "" : it.app;
            if (nome.isEmpty() || contemIgnoreCase(contados, nome)) {
                continue;
            }
            contados.add(nome);
            int quantos = 0;
            for (Item outro : itens) {
                if (nome.equalsIgnoreCase(outro.app)) {
                    quantos++;
                }
            }
            if (quantos > maior) {
                maior = quantos;
                campeao = nome;
            }
        }
        return campeao;
    }

    /**
     * Lista em texto das notificacoes, pronta para o MiMo responder
     * na conversa com dados de verdade.
     */
    public static String descreverParaIA(Context context, int maximo) {
        List<Item> itens = listar(context);
        if (itens.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        SimpleDateFormat fmt = new SimpleDateFormat("dd/MM 'às' HH:mm", new Locale("pt", "BR"));

        int n = 1;
        for (Item it : itens) {
            if (n > maximo) {
                break;
            }
            sb.append("  ").append(n).append(") ").append(it.app);
            if (it.quando > 0) {
                sb.append(" (").append(fmt.format(new Date(it.quando))).append(")");
            }
            sb.append(": ");
            if (!it.titulo.isEmpty()) {
                sb.append(it.titulo);
            }
            if (!it.texto.isEmpty()) {
                sb.append(it.titulo.isEmpty() ? "" : " — ").append(it.texto);
            }
            sb.append("\n");
            n++;
        }
        return sb.toString();
    }

    /** Guarda o ultimo resumo mostrado, para consulta rapida. */
    public static void guardarUltimoResumo(Context context, String resumo) {
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putString(CHAVE_ULTIMO, resumo == null ? "" : resumo).apply();
        } catch (Exception ignored) {
        }
    }

    public static String ultimoResumo(Context context) {
        try {
            return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getString(CHAVE_ULTIMO, "");
        } catch (Exception e) {
            return "";
        }
    }

    // ==================== PRIVACIDADE E FILTROS ====================

    /**
     * Limpa o texto da notificacao, escondendo codigos sensiveis
     * e deixando tudo legivel e curto.
     */
    private static String limpar(String texto) {
        if (texto == null) {
            return "";
        }
        String t = texto.replaceAll("\\s+", " ").trim();

        // Esconde sequencias de 4 a 8 digitos (codigos de verificacao, tokens).
        t = t.replaceAll("(?<!\\d)\\d{4,8}(?!\\d)", "••••");

        // Esconde numeros longos (cartoes, contas, protocolos).
        t = t.replaceAll("(?<!\\d)\\d{9,}(?!\\d)", "••••");

        if (t.length() > 140) {
            t = t.substring(0, 140) + "…";
        }
        return t;
    }

    /** Algumas notificacoes nao merecem entrar no Radar. */
    public static boolean deveIgnorar(String pacote, String titulo) {
        if (pacote == null) {
            return true;
        }
        String p = pacote.toLowerCase(new Locale("pt", "BR"));

        // A propria notificacao permanente do Super MiMo.
        if (p.contains("supermimo")) {
            return true;
        }

        // Servicos do proprio sistema, que so poluem.
        String[] ignorar = {
                "android.system", "com.android.systemui", "com.android.providers",
                "com.xiaomi.misettings", "com.miui.securitycenter", "com.android.vending"
        };
        for (String i : ignorar) {
            if (p.equalsIgnoreCase(i)) {
                return true;
            }
        }

        if (titulo != null && titulo.trim().isEmpty()) {
            return false;
        }
        return false;
    }

    /** Transforma o nome do pacote em algo legivel, quando falta o nome do app. */
    private static String nomeBonitoDoPacote(String pacote) {
        if (pacote == null || pacote.isEmpty()) {
            return "Aplicativo";
        }
        try {
            String[] partes = pacote.split("\\.");
            String ultimo = partes[partes.length - 1];
            if (ultimo.isEmpty()) {
                return "Aplicativo";
            }
            return ultimo.substring(0, 1).toUpperCase(new Locale("pt", "BR")) + ultimo.substring(1);
        } catch (Exception e) {
            return "Aplicativo";
        }
    }

    private static boolean contemIgnoreCase(List<String> lista, String valor) {
        for (String s : lista) {
            if (s.equalsIgnoreCase(valor)) {
                return true;
            }
        }
        return false;
    }
}
