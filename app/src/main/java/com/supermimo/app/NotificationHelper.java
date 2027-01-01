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
 *  - o usuario escolhe se quer ver tambem as notificacoes do sistema;
 *  - o usuario pode apagar tudo quando quiser.
 *
 * Filtro em tres niveis:
 *  - entram sempre: seguranca, atualizacoes, bateria, armazenamento, permissoes;
 *  - entram: aplicativos de mensagem, banco, email e calendario;
 *  - ficam de fora: apenas o que e ruido puro (musica tocando, GPS ativo, download).
 */
public class NotificationHelper {

    private static final String PREFS = "supermimo_radar";
    private static final String CHAVE_ITENS = "itens";
    private static final String CHAVE_ULTIMO = "ultimo_resumo";
    private static final String CHAVE_SISTEMA = "incluir_sistema";

    /** Limite de notificacoes guardadas ao mesmo tempo. */
    private static final int MAX_ITENS = 60;

    /** Uma notificacao capturada pelo Radar. */
    public static class Item {
        public String app = "";
        public String pacote = "";
        public String titulo = "";
        public String texto = "";
        public long quando = 0;
        public boolean doSistema = false;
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
                ComponentName cn = ComponentName.unflattenFromString(p);
                if (cn != null && cn.getPackageName().equals(context.getPackageName())) {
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

    // ==================== PREFERENCIA: NOTIFICACOES DO SISTEMA ====================

    /** O Radar deve guardar tambem as notificacoes do sistema? Padrao: sim. */
    public static boolean incluirSistema(Context context) {
        try {
            return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getBoolean(CHAVE_SISTEMA, true);
        } catch (Exception e) {
            return true;
        }
    }

    public static void setIncluirSistema(Context context, boolean incluir) {
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putBoolean(CHAVE_SISTEMA, incluir).apply();
        } catch (Exception ignored) {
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
            boolean sistema = ehDoSistema(pacote);

            String nome = nomeApp == null || nomeApp.trim().isEmpty()
                    ? nomeBonitoDoPacote(pacote) : nomeApp.trim();
            if (sistema && !nome.toLowerCase(new Locale("pt", "BR")).contains("sistema")) {
                nome = nome + " • Sistema";
            }

            List<Item> itens = listar(context);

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
            novo.doSistema = sistema;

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
                it.doSistema = o.optBoolean("sistema", false);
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
                o.put("sistema", it.doSistema);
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

    /** Apaga apenas as notificacoes do sistema. */
    public static void limparSistema(Context context) {
        try {
            List<Item> itens = listar(context);
            List<Item> filtrados = new ArrayList<>();
            for (Item it : itens) {
                if (!it.doSistema) {
                    filtrados.add(it);
                }
            }
            salvarLista(context, filtrados);
        } catch (Exception ignored) {
        }
    }

    // ==================== RESUMOS ====================

    public static int contar(Context context) {
        return listar(context).size();
    }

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

    public static int contarSistema(Context context) {
        int total = 0;
        for (Item it : listar(context)) {
            if (it.doSistema) {
                total++;
            }
        }
        return total;
    }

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
        int sistema = contarSistema(context);

        StringBuilder sb = new StringBuilder();
        sb.append(total).append(total == 1 ? " notificação guardada" : " notificações guardadas");
        if (sistema > 0) {
            sb.append(" • ").append(sistema).append(sistema == 1 ? " do sistema" : " do sistema");
        }
        if (recentes > 0 && recentes != total) {
            sb.append(" • ").append(recentes).append(" nas últimas 24 horas");
        }
        if (apps > 0) {
            sb.append(" • ").append(apps).append(apps == 1 ? " aplicativo" : " aplicativos");
        }
        return sb.toString();
    }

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

    /** Lista em texto das notificacoes, pronta para o MiMo responder. */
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

    private static String limpar(String texto) {
        if (texto == null) {
            return "";
        }
        String t = texto.replaceAll("\\s+", " ").trim();
        t = t.replaceAll("(?<!\\d)\\d{4,8}(?!\\d)", "••••");
        t = t.replaceAll("(?<!\\d)\\d{9,}(?!\\d)", "••••");
        if (t.length() > 140) {
            t = t.substring(0, 140) + "…";
        }
        return t;
    }

    /** Esta notificacao vem do sistema Android ou do proprio fabricante? */
    public static boolean ehDoSistema(String pacote) {
        if (pacote == null) {
            return false;
        }
        String p = pacote.toLowerCase(new Locale("pt", "BR"));
        return p.startsWith("com.android.")
                || p.startsWith("android.")
                || p.startsWith("com.miui.")
                || p.startsWith("com.xiaomi.")
                || p.equals("android");
    }

    /**
     * Filtro inteligente: decide o que merece entrar no Radar.
     * Notificacoes importantes do sistema entram; ruido puro fica de fora.
     */
    public static boolean deveIgnorar(Context context, String pacote, String titulo, String texto) {
        if (pacote == null) {
            return true;
        }
        String p = pacote.toLowerCase(new Locale("pt", "BR"));

        // A propria notificacao do Super MiMo nunca entra.
        if (p.contains("supermimo")) {
            return true;
        }

        String t = (titulo == null ? "" : titulo).toLowerCase(new Locale("pt", "BR"));
        String d = (texto == null ? "" : texto).toLowerCase(new Locale("pt", "BR"));
        String tudo = t + " " + d;

        // Notificacoes do sistema: passam, exceto ruido puro.
        if (ehDoSistema(p)) {

            // Se o usuario desligou as notificacoes do sistema, respeitamos.
            if (context != null && !incluirSistema(context)) {
                return true;
            }

            // Ruido puro do sistema, que nao ajuda em nada.
            String[] ruido = {
                    "reproduzindo", "tocando agora", "playing", "music",
                    "navegacao ativa", "gps ativo", "localizacao ativa",
                    "USB", "carregando via usb", "depuração usb",
                    "teclado", "keyboard", "seletor de metodo",
                    "vpn ativa", "modo aviao"
            };
            for (String r : ruido) {
                if (tudo.contains(r.toLowerCase(new Locale("pt", "BR")))) {
                    return true;
                }
            }

            // Tudo mais do sistema entra: atualizacoes, seguranca, bateria,
            // armazenamento, permissoes, rede e afins.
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
