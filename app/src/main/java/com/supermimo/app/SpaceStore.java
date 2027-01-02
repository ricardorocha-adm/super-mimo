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
 *
 * VERSAO BLINDADA — protecoes contra perda de dados:
 *  1. Se a leitura da lista falhar, NADA e gravado por cima.
 *  2. Existe uma copia de reserva da lista, restaurada automaticamente.
 *  3. Uma lista menor so e gravada quando o usuario apagou de proposito.
 *  4. Gravacoes usam commit(), que grava na hora.
 */
public class SpaceStore {

    private static final String PREFS = "super_mimo_spaces";
    private static final String KEY_LISTA = "espacos";
    private static final String KEY_RESERVA = "espacos_bak";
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

    /** Verdadeiro quando nao conseguimos ler a lista guardada. */
    private boolean leituraFalhou = false;

    /** Verdadeiro apenas durante uma exclusao pedida pelo usuario. */
    private boolean exclusaoAutorizada = false;

    public static synchronized SpaceStore get(Context context) {
        if (instancia == null) {
            instancia = new SpaceStore(context.getApplicationContext());
        }
        return instancia;
    }

    /** Forca a releitura da lista. Usado apos restaurar um backup. */
    public static synchronized void recarregar(Context context) {
        try {
            if (instancia != null) {
                instancia.carregar();
            } else {
                get(context);
            }
        } catch (Exception ignored) {
        }
    }

    private SpaceStore(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        carregar();
    }

    // ==================== LEITURA ====================

    /** Lista completa, com the MiMo Hub sempre em primeiro. */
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
        if (id == null || id.isEmpty() || !existe(id)) {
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
        if (id == null || id.isEmpty() || !existe(id)) {
            id = Space.ID_HUB;
        }
        prefs.edit().putString(KEY_ATIVO, id).commit();
    }

    /** Verdadeiro quando o identificador pertence a um espaco existente. */
    private boolean existe(String id) {
        if (id == null) {
            return false;
        }
        for (Space s : espacos) {
            if (s != null && id.equals(s.id)) {
                return true;
            }
        }
        return false;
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
            // BLINDAGEM: aqui a diminuicao da lista foi pedida pelo usuario.
            exclusaoAutorizada = true;
            salvar();
            exclusaoAutorizada = false;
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
        prefs.edit().putBoolean(KEY_MIGRADO, true).commit();
    }

    // ==================== INTERNO (BLINDADO) ====================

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

        // BLINDAGEM: se a leitura falhou, nao gravamos nada por cima.
        if (!leituraFalhou) {
            salvar();
        }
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

    /** Le a lista de espacos. Se falhar, tenta a reserva e nao grava nada. */
    private void carregar() {
        espacos = new ArrayList<>();
        leituraFalhou = false;

        try {
            String json = prefs.getString(KEY_LISTA, "");

            if (json != null && !json.isEmpty()) {
                List<Space> lidos = lerLista(json);

                if (lidos.isEmpty()) {
                    // Havia texto guardado, mas nada pode ser lido.
                    leituraFalhou = true;
                } else {
                    espacos.addAll(lidos);
                }
            }
        } catch (Exception e) {
            leituraFalhou = true;
        }

        if (leituraFalhou) {
            // Tenta recuperar da copia de reserva.
            try {
                String reserva = prefs.getString(KEY_RESERVA, "");
                List<Space> recuperados = lerLista(reserva);
                if (!recuperados.isEmpty()) {
                    espacos.clear();
                    espacos.addAll(recuperados);
                    leituraFalhou = false;
                    salvar();
                }
            } catch (Exception ignored) {
            }
        }

        garantirHub();
    }

    /** Converte um texto JSON em lista de espacos. */
    private List<Space> lerLista(String json) {
        List<Space> lidos = new ArrayList<>();
        try {
            if (json == null || json.isEmpty()) {
                return lidos;
            }
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                Space s = Space.deJson(o);
                if (s != null) {
                    lidos.add(s);
                }
            }
        } catch (Exception ignored) {
        }
        return lidos;
    }

    /** Grava a lista de espacos, com todas as protecoes. */
    private void salvar() {
        // BLINDAGEM 1: nunca grava por cima de algo que nao conseguimos ler.
        if (leituraFalhou) {
            return;
        }

        try {
            JSONArray arr = new JSONArray();
            for (Space s : espacos) {
                if (s != null) {
                    arr.put(s.paraJson());
                }
            }
            String novo = arr.toString();

            String atual = prefs.getString(KEY_LISTA, "");
            int atualQtd = lerLista(atual).size();

            // BLINDAGEM 2: uma lista menor so e gravada se o usuario apagou.
            if (atualQtd > espacos.size() && !exclusaoAutorizada) {
                return;
            }

            // Guarda a versao anterior como reserva.
            if (atual != null && !atual.isEmpty() && !atual.equals(novo)) {
                prefs.edit().putString(KEY_RESERVA, atual).commit();
            }

            prefs.edit().putString(KEY_LISTA, novo).commit();
        } catch (Exception ignored) {
        }
    }
}
