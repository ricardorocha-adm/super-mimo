package com.supermimo.app;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * Um espaco do Super MiMo.
 *
 * Cada espaco guarda a propria conversa, com nome, icone e descricao.
 * O espaco principal e o MiMo Hub: a caixa de entrada, onde tudo chega
 * antes de ser direcionado. Ele e fixo e nao pode ser apagado.
 */
public class Space {

    /** Identificador fixo do MiMo Hub. */
    public static final String ID_HUB = "mimo_hub";

    /** Identificador unico do espaco. */
    public String id = "";

    /** Nome escolhido pelo usuario. */
    public String nome = "";

    /** Icone do espaco. */
    public String icone = "\uD83D\uDCE5";

    /** Descricao opcional. */
    public String descricao = "";

    /** Quando o espaco foi criado. */
    public long criadoEm = 0L;

    /** Ordem de exibicao na lista. */
    public int ordem = 0;

    public Space() {
    }

    public Space(String id, String nome, String icone, String descricao, long criadoEm, int ordem) {
        this.id = id;
        this.nome = nome == null ? "" : nome.trim();
        this.icone = (icone == null || icone.trim().isEmpty()) ? "\uD83D\uDCE5" : icone.trim();
        this.descricao = descricao == null ? "" : descricao.trim();
        this.criadoEm = criadoEm;
        this.ordem = ordem;
    }

    /** Verdadeiro quando este e o MiMo Hub. */
    public boolean ehHub() {
        return ID_HUB.equals(id);
    }

    /** Espaco pronto do MiMo Hub. */
    public static Space criarHub() {
        return new Space(ID_HUB,
                "MiMo Hub",
                "\uD83D\uDCE5",
                "Caixa de entrada • tudo chega por aqui",
                System.currentTimeMillis(),
                0);
    }

    /** Identificador novo, baseado no horario. */
    public static String novoId() {
        return "espaco_" + System.currentTimeMillis();
    }

    // ==================== JSON ====================

    public JSONObject paraJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("nome", nome);
            o.put("icone", icone);
            o.put("descricao", descricao);
            o.put("criadoEm", criadoEm);
            o.put("ordem", ordem);
        } catch (JSONException ignored) {
        }
        return o;
    }

    public static Space deJson(JSONObject o) {
        if (o == null) {
            return null;
        }
        try {
            Space s = new Space();
            s.id = o.optString("id", novoId());
            s.nome = o.optString("nome", "Espaço");
            s.icone = o.optString("icone", "\uD83D\uDCE5");
            s.descricao = o.optString("descricao", "");
            s.criadoEm = o.optLong("criadoEm", System.currentTimeMillis());
            s.ordem = o.optInt("ordem", 0);
            return s;
        } catch (Exception e) {
            return null;
        }
    }
}
