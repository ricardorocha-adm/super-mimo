package com.supermimo.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Guarda os espacos do Super MiMo.
 *
 * Regras:
 *  - O MiMo Hub sempre existe, e sempre e o primeiro da lista.
 *  - O MiMo Hub nao pode ser renomeado nem apagado.
 *  - Os demais espacos podem ser criados, editados e apagados.
 *  - Existe sempre um espaco ativo, usado pela tela de conversa.
 */
public class SpaceStore {

    private static final String PREFS = "super_mimo_spaces";
    private static final String KEY_LISTA = "espacos";
    private static final String KEY_ATIVO = "espaco_ativo";
    private static final String KEY_MIGRADO = "migracao_conversa_feita";

    /** Icones disponiveis para os espacos. */
    public static final String[] ICONES = {
            "\uD83D\uDCBC", // trabalho
            "\u2708\uFE0F", // viagem
            "\uD83D\uDCDA", // estudos
            "\uD83C\uDFE0", // casa
            "\uD83D\uDCA1", // ideias
            "\u2764\uFE0F", // saude
            "\uD83C\uDFAF", // metas
            "\uD83C\uDFB5", // musica
            "\uD83C\uDFCB\uFE0F", // treino
            "\uD83C\uDF73", // receitas
            "\uD83D\uDCB0", // dinheiro
            "\uD83D\uDE97", // carro
            "\uD83D\uDC36", // pets
            "\uD83C\uDFAE", // lazer
            "\u271D\uFE0F", // fe
            "\uD83D\uDCF1"  // tecnologia
    };

    private static SpaceStore instancia;

    private final SharedPreferences prefs;
    private List<Space> espacos;

    public static synchronized SpaceStore get(Context context) {
        if (instancia == null) {
            instancia = new SpaceStore(context.getApplicationContext());
        }
        return instancia;
    }

    private SpaceStore(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        carregar();
    }

    // ==================== LEITURA ====================

    /** Lista completa, com o MiMo Hub sempre em primeiro. */
    public synchronized List<Space> listar() {
        garantirHub();
        List<Space> copia = new ArrayList<>(espacos);
        ordenar(copia);
        return copia;
    }

    /** Busca um espaco pelo identificador. */
    public synchronized Space buscar(String id) {
        if (id == null || id.isEmpty()) {
            return buscarHub();
        }
        for (Space s : espacos) {
            if (id.equals(s.id)) {
                return s;
            }
        }
        return buscarHub();
    }

    /** O MiMo Hub. */
    public synchronized Space buscarHub() {
        garantirHub();
        for (Space s : espacos) {
            if (s.ehHub()) {
                return s;
            }
        }
        Space hub = Space.criarHub();
        espacos.add(0, hub);
        salvar();
        return hub;
    }

    /** Quantos espacos o usuario criou, sem contar o Hub. */
    public synchronized int contarCriados() {
        int total = 0;
        for (Space s : espacos) {
            if (!s.ehHub()) {
                total++;
            }
        }
        return total;
    }

    // ==================== ESPACO ATIVO ====================

    /** Identificador do espaco aberto na conversa. */
    public synchronized String idAtivo() {
        String id = prefs.getString(KEY_ATIVO, Space.ID_HUB);
        if (id == null || id.isEmpty() || buscar(id) == null) {
            return Space.ID_HUB;
        }
        return id;
    }

    /** Espaco aberto na conversa. */
    public synchronized Space ativo() {
        return buscar(idAtivo());
    }

    /** Define o espaco aberto na conversa. */
    public synchronized void setAtivo(String id) {
        if (id == null || id.isEmpty() || buscar(id) == null) {
            id = Space.ID_HUB;
        }
        prefs.edit().putString(KEY_ATIVO, id).apply();
    }

    // ==================== CRIAR, EDITAR E APAGAR ====================

    /** Cria um espaco novo e devolve ele pronto. */
    public synchronized Space criar(String nome, String icone, String descricao) {
        garantirHub();

        String nomeLimpo = nome == null ? "" : nome.trim();
        if (nomeLimpo.isEmpty()) {
            nomeLimpo = "Novo espaço";
        }

        String iconeLimpo = (icone == null || icone.trim().isEmpty())
                ? ICONES[0] : icone.trim();

        int ordem = maiorOrdem() + 1;

        Space novo = new Space(Space.novoId(), nomeLimpo, iconeLimpo,
                descricao, System.currentTimeMillis(), ordem);

        espacos.add(novo);
        salvar();
        return novo;
    }

    /** Atualiza nome, icone e descricao. O MiMo Hub nao pode ser alterado. */
    public synchronized boolean atualizar(String id, String nome, String icone, String descricao) {
        Space s = buscar(id);

        if (s == null || s.ehHub()) {
            return false;
        }

        String nomeLimpo = nome == null ? "" : nome.trim();
        if (nomeLimpo.isEmpty()) {
            return false;
        }

        s.nome = nomeLimpo;
        s.icone = (icone == null || icone.trim().isEmpty()) ? s.icone : icone.trim();
        s.descricao = descricao == null ? "" : descricao.trim();

        salvar();
        return true;
    }

    /** Apaga um espaco. O MiMo Hub nunca pode ser apagado. */
    public synchronized boolean apagar(String id) {
        if (id == null || Space.ID_HUB.equals(id)) {
            return false;
        }

        boolean removido = false;
        for (int i = espacos.size() - 1; i >= 0; i--) {
            if (id.equals(espacos.get(i).id)) {
                espacos.remove(i);
                removido = true;
            }
        }

        if (removido) {
            if (id.equals(idAtivo())) {
                setAtivo(Space.ID_HUB);
            }
            salvar();
        }

        return removido;
    }

    /** Verdadeiro quando o nome ja existe em outro espaco. */
    public synchronized boolean nomeRepetido(String nome, String idIgnorado) {
        if (nome == null) {
            return false;
        }
        String alvo = nome.trim().toLowerCase();
        if (alvo.isEmpty()) {
            return false;
        }

        for (Space s : espacos) {
            if (idIgnorado != null && idIgnorado.equals(s.id)) {
                continue;
            }
            if (s.nome != null && s.nome.trim().toLowerCase().equals(alvo)) {
                return true;
            }
        }
        return false;
    }

    // ==================== MIGRACAO DA CONVERSA ANTIGA ====================

    /** Verdadeiro quando a conversa antiga ja foi movida para o MiMo Hub. */
    public synchronized boolean conversaAntigaMigrada() {
        return prefs.getBoolean(KEY_MIGRADO, false);
    }

    /** Marca que a conversa antiga ja foi movida para o MiMo Hub. */
    public synchronized void marcarConversaAntigaMigrada() {
        prefs.edit().putBoolean(KEY_MIGRADO, true).apply();
    }

    // ==================== INTERNO ====================

    private void garantirHub() {
        if (espacos == null) {
            espacos = new ArrayList<>();
        }

        for (Space s : espacos) {
            if (s != null && s.ehHub()) {
                return;
            }
        }

        espacos.add(0, Space.criarHub());
        salvar();
    }

    private int maiorOrdem() {
        int maior = 0;
        for (Space s : espacos) {
            if (s != null && s.ordem > maior) {
                maior = s.ordem;
            }
        }
        return maior;
    }

    private void ordenar(List<Space> lista) {
        try {
            Collections.sort(lista, new Comparator<Space>() {
                @Override
                public int compare(Space a, Space b) {
                    if (a.ehHub()) {
                        return -1;
                    }
                    if (b.ehHub()) {
                        return 1;
                    }
                    return Integer.compare(a.ordem, b.ordem);
                }
            });
        } catch (Exception ignored) {
        }
    }

    private void carregar() {
        espacos = new ArrayList<>();

        try {
            String json = prefs.getString(KEY_LISTA, "");
            if (json != null && !json.isEmpty()) {
                JSONArray arr = new JSONArray(json);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    Space s = Space.deJson(o);
                    if (s != null) {
                        espacos.add(s);
                    }
                }
            }
        } catch (Exception ignored) {
        }

        garantirHub();
    }

    private void salvar() {
        try {
            JSONArray arr = new JSONArray();
            for (Space s : espacos) {
                if (s != null) {
                    arr.put(s.paraJson());
                }
            }
            prefs.edit().putString(KEY_LISTA, arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }
}
