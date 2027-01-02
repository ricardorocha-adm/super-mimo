package com.supermimo.app;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.UriPermission;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import java.io.OutputStream;
import java.util.List;

/**
 * Guarda e confere a pasta de destino do backup exportado.
 *
 * Por que esta classe existe:
 * o Android moderno entrega a permissao de pasta de um jeito que variavel
 * entre fabricantes. Em alguns aparelhos (Xiaomi/HyperOS, por exemplo) o
 * metodo antigo recusava uma pasta que o Android tinha acabado de liberar,
 * e o usuario via "Sem acesso a pasta" logo depois de autorizar.
 *
 * Aqui a conferencia e feita em camadas, e o motivo real da recusa e
 * devolvido em texto - assim nunca mais ficamos as cegas.
 *
 * A pasta e gravada na MESMA gaveta e na MESMA chave que o
 * BackupExportHelper usa ("super_mimo_export" / "pasta_uri"), para que
 * todo o resto do backup continue funcionando sem mudanca.
 */
public final class PastaBackupHelper {

    // Precisa ser identico ao BackupExportHelper.
    private static final String PREFS = "super_mimo_export";
    private static final String K_PASTA = "pasta_uri";

    /** Resultado da tentativa de guardar a pasta, com o motivo em texto. */
    public static final class Guardado {
        public final boolean ok;
        public final String motivo;

        Guardado(boolean ok, String motivo) {
            this.ok = ok;
            this.motivo = motivo;
        }
    }

    private PastaBackupHelper() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ==================== GUARDAR A PASTA ====================

    /**
     * Toma a permissao permanente e guarda a pasta.
     * So devolve false quando REALMENTE nao deu acesso.
     */
    public static Guardado guardar(Context context, Uri uri) {
        if (context == null) {
            return new Guardado(false, "Contexto inválido.");
        }
        if (uri == null) {
            return new Guardado(false, "Nenhuma pasta foi escolhida.");
        }

        Context app = context.getApplicationContext();
        ContentResolver cr = app.getContentResolver();

        boolean ehArvore;
        try {
            ehArvore = DocumentsContract.isTreeUri(uri);
        } catch (Exception e) {
            ehArvore = false;
        }

        // Se nao veio como arvore, tentamos converter para arvore.
        Uri alvo = uri;
        if (!ehArvore) {
            try {
                String id = DocumentsContract.getDocumentId(uri);
                alvo = DocumentsContract.buildTreeDocumentUri(uri.getAuthority(), id);
                ehArvore = true;
            } catch (Exception e) {
                // Seguimos com a uri original e testamos na pratica.
                alvo = uri;
            }
        }

        // 1) Permissao permanente - o passo que falhava.
        boolean permissaoTomada = false;
        try {
            int flags = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
            cr.takePersistableUriPermission(alvo, flags);
            permissaoTomada = true;
        } catch (SecurityException e) {
            // Alguns aparelhos negam a escrita e aceitam so a leitura.
            try {
                cr.takePersistableUriPermission(alvo, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                permissaoTomada = true;
            } catch (Exception e2) {
                permissaoTomada = false;
            }
        } catch (Exception e) {
            permissaoTomada = false;
        }

        // 2) Teste real: conseguimos enxergar o que existe dentro da pasta?
        boolean enxerga = consegueListar(cr, alvo);

        // 3) Teste real: conseguimos criar um arquivo dentro da pasta?
        boolean escreve = consegueEscrever(cr, alvo);

        if (escreve || (permissaoTomada && enxerga)) {
            prefs(app).edit().putString(K_PASTA, alvo.toString()).commit();
            return new Guardado(true, "");
        }

        StringBuilder motivo = new StringBuilder();
        motivo.append("A pasta foi escolhida, mas o Android não liberou a gravação nela.\n\n");
        motivo.append("Permissão guardada: ").append(permissaoTomada ? "sim" : "não").append("\n");
        motivo.append("Enxerga a pasta: ").append(enxerga ? "sim" : "não").append("\n");
        motivo.append("Consegue gravar: ").append(escreve ? "sim" : "não").append("\n\n");
        motivo.append("Tente uma pasta dentro de Documentos, e não a raiz do aparelho.");
        return new Guardado(false, motivo.toString());
    }

    private static boolean consegueListar(ContentResolver cr, Uri arvore) {
        Cursor c = null;
        try {
            Uri filhos = DocumentsContract.buildChildDocumentsUriUsingTree(
                    arvore, DocumentsContract.getTreeDocumentId(arvore));
            c = cr.query(filhos, new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID},
                    null, null, null);
            return c != null;
        } catch (Exception e) {
            return false;
        } finally {
            if (c != null) {
                try { c.close(); } catch (Exception ignored) { }
            }
        }
    }

    private static boolean consegueEscrever(ContentResolver cr, Uri arvore) {
        Uri teste = null;
        try {
            Uri pastaDoc = DocumentsContract.buildDocumentUriUsingTree(
                    arvore, DocumentsContract.getTreeDocumentId(arvore));
            teste = DocumentsContract.createDocument(cr, pastaDoc, "text/plain",
                    "supermimo-teste.tmp");
            if (teste == null) {
                return false;
            }
            try (OutputStream out = cr.openOutputStream(teste)) {
                if (out != null) {
                    out.write("ok".getBytes("UTF-8"));
                    out.flush();
                }
            }
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            if (teste != null) {
                try { DocumentsContract.deleteDocument(cr, teste); } catch (Exception ignored) { }
            }
        }
    }

    // ==================== CONFERIR DEPOIS ====================

    /** Existe uma pasta guardada e ainda acessivel? */
    public static boolean temAcesso(Context context) {
        Context app = context.getApplicationContext();
        Uri u = pasta(app);
        if (u == null) {
            return false;
        }
        try {
            List<UriPermission> permissoes = app.getContentResolver().getPersistedUriPermissions();
            for (UriPermission p : permissoes) {
                if (p.isReadPermission() && u.toString().startsWith(p.getUri().toString())) {
                    return true;
                }
            }
        } catch (Exception ignored) {
        }
        // Mesmo sem constar na lista, vale o teste pratico.
        return consegueListar(app.getContentResolver(), u);
    }

    public static Uri pasta(Context context) {
        String valor = prefs(context).getString(K_PASTA, "");
        if (valor == null || valor.isEmpty()) {
            return null;
        }
        try {
            return Uri.parse(valor);
        } catch (Exception e) {
            return null;
        }
    }

    /** Nome amigavel da pasta, para mostrar na tela. */
    public static String nomeDaPasta(Context context) {
        Uri u = pasta(context);
        if (u == null) {
            return "nenhuma escolhida";
        }
        try {
            String id = DocumentsContract.getTreeDocumentId(u);
            if (id != null && id.contains(":")) {
                String caminho = id.substring(id.indexOf(':') + 1);
                if (!caminho.trim().isEmpty()) {
                    return caminho;
                }
            }
            if (id != null && !id.trim().isEmpty()) {
                return id;
            }
        } catch (Exception ignored) {
        }
        return "pasta escolhida";
    }
}
