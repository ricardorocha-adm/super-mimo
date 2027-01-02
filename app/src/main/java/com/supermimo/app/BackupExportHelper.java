package com.supermimo.app;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.widget.Button;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Exportacao do Super MiMo para uma pasta escolhida pelo usuario.
 *
 * Fluxo aprovado pelo Ricardo:
 * "ao clicar no botao de exportar eu tenha a opcao de 'agora' e 'programar',
 *  onde eu seleciono uma pasta de destino, escolho a periodicidade e ele faz
 *  sozinho, salvando em cima os arquivos para nao criar milhares de backups."
 *
 * A copia interna continua no BackupHelper. Este helper cuida do arquivo
 * externo, da substituicao segura e da exportacao programada.
 */
public final class BackupExportHelper {

    public static final int MANUAL = 0;
    public static final int DIARIA = 1;
    public static final int SEMANAL = 2;
    public static final String NOME_ARQUIVO = "SuperMiMo-backup.json";

    private static final String PREFS = "super_mimo_export";
    private static final String K_PASTA = "pasta_uri";
    private static final String K_ARQUIVO = "arquivo_uri";
    private static final String K_NOME = "arquivo_nome";
    private static final String K_FREQ = "frequencia";
    private static final String K_ULTIMA = "ultima_exportacao";
    private static final String K_TENTATIVA = "ultima_tentativa";
    private static final String K_ERRO = "ultimo_erro";
    private static final String K_ANTIGO = "arquivo_antigo";
    private static final String K_ANTIGO_PASTA = "arquivo_antigo_pasta";
    private static final String K_NOVO = "arquivo_em_gravacao";
    private static final String K_NOVO_PASTA = "arquivo_em_gravacao_pasta";
    private static final String K_AGENDA = "assinatura_agendamento";

    private static final String FORMATO = "super-mimo-backup";
    private static final String MIME_JSON = "application/json";
    private static final long DIA = 24L * 60L * 60L * 1000L;
    private static final long ESPERA_APOS_FALHA = 30L * 60L * 1000L;
    private static final int JOB_ID = 7601;
    private static final int MAX_ARQUIVO = 32 * 1024 * 1024;
    private static final Locale PT_BR = new Locale("pt", "BR");

    private static final Object TRAVA = new Object();
    private static final AtomicBoolean CHECAGEM_PENDENTE = new AtomicBoolean(false);

    private BackupExportHelper() {
    }

    public static final class Resultado {
        public final boolean ok;
        public final String mensagem;

        private Resultado(boolean ok, String mensagem) {
            this.ok = ok;
            this.mensagem = mensagem;
        }
    }

    private static final class Documento {
        final Uri uri;
        final String nome;

        Documento(Uri uri, String nome) {
            this.uri = uri;
            this.nome = nome;
        }
    }

    private static final class Gravado {
        final String nome;
        final String aviso;

        Gravado(String nome, String aviso) {
            this.nome = nome;
            this.aviso = aviso;
        }
    }

    // ==================== CONFIGURACAO ====================

    private static SharedPreferences preferencias(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static Uri pasta(Context c) {
        String valor = preferencias(c).getString(K_PASTA, "");
        if (valor == null || valor.isEmpty()) {
            return null;
        }
        try {
            return Uri.parse(valor);
        } catch (Exception e) {
            return null;
        }
    }

    public static int frequencia(Context c) {
        int f = preferencias(c).getInt(K_FREQ, MANUAL);
        return (f == DIARIA || f == SEMANAL) ? f : MANUAL;
    }

    public static long ultimaExportacao(Context c) {
        return preferencias(c).getLong(K_ULTIMA, 0L);
    }

    public static String ultimoErro(Context c) {
        return preferencias(c).getString(K_ERRO, "");
    }

    public static boolean definirPasta(Context context, Uri uri) {
        if (uri == null || !DocumentsContract.isTreeUri(uri)) {
            return false;
        }
        Context app = context.getApplicationContext();
        Uri anterior = pasta(app);
        ContentResolver cr = app.getContentResolver();
        int permissoes = Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
        try {
            cr.takePersistableUriPermission(uri, permissoes);
            if (!temAcesso(app)) {
                return false;
            }
            String nova = uri.toString();
            String velha = anterior == null ? "" : anterior.toString();
            SharedPreferences.Editor ed = preferencias(app).edit()
                    .putString(K_PASTA, nova)
                    .putString(K_ERRO, "");
            if (!nova.equals(velha)) {
                ed.remove(K_ARQUIVO).remove(K_NOME);
            }
            boolean salvo = ed.commit();
            if (salvo) {
                agendar(app);
            }
            return salvo;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean temAcesso(Context c) {
        return temAcessoNaPasta(c, pasta(c));
    }

    private static boolean temAcessoNaPasta(Context c, Uri uri) {
        if (uri == null || !DocumentsContract.isTreeUri(uri)) {
            return false;
        }
        try {
            for (android.content.UriPermission p
                    : c.getApplicationContext().getContentResolver().getPersistedUriPermissions()) {
                if (uri.equals(p.getUri()) && p.isReadPermission() && p.isWritePermission()) {
                    return true;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    public static String nomeDaPasta(Context context) {
        Context app = context.getApplicationContext();
        Uri uri = pasta(app);
        if (uri == null) {
            return "nenhuma escolhida ainda";
        }
        try {
            Uri doc = DocumentsContract.buildDocumentUriUsingTree(
                    uri, DocumentsContract.getTreeDocumentId(uri));
            try (Cursor cursor = app.getContentResolver().query(
                    doc, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    String nome = cursor.getString(0);
                    if (nome != null && !nome.trim().isEmpty()) {
                        return nome;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return "pasta escolhida";
    }

    public static void definirFrequencia(Context c, int f) {
        int nova = (f == DIARIA || f == SEMANAL) ? f : MANUAL;
        preferencias(c).edit().putInt(K_FREQ, nova).commit();
        agendar(c);
    }

    private static long intervalo(int f) {
        return f == DIARIA ? DIA : f == SEMANAL ? 7L * DIA : 0L;
    }

    public static String nomeDaFrequencia(int f) {
        if (f == DIARIA) {
            return "Diária";
        }
        if (f == SEMANAL) {
            return "Semanal";
        }
        return "Desligada";
    }

    public static String formatarData(long instante) {
        return new SimpleDateFormat("dd/MM 'às' HH:mm", PT_BR).format(new Date(instante));
    }

    // ==================== AUTOMATICO ====================

    public static void aoAbrir(Context context) {
        final Context app = context.getApplicationContext();
        agendar(app);
        if (!automaticoDevido(app) || !CHECAGEM_PENDENTE.compareAndSet(false, true)) {
            return;
        }
        new Thread(() -> {
            try {
                executarSeVencido(app);
            } finally {
                CHECAGEM_PENDENTE.set(false);
            }
        }, "SuperMiMo-backup").start();
    }

    public static boolean automaticoDevido(Context c) {
        int f = frequencia(c);
        long intervalo = intervalo(f);
        if (intervalo == 0L || !temAcesso(c)) {
            return false;
        }
        long agora = System.currentTimeMillis();
        long ultima = ultimaExportacao(c);
        if (ultima > 0L && agora >= ultima && agora - ultima < intervalo) {
            return false;
        }
        long tentativa = preferencias(c).getLong(K_TENTATIVA, 0L);
        return tentativa <= 0L || agora < tentativa || agora - tentativa >= ESPERA_APOS_FALHA;
    }

    public static void executarSeVencido(Context context) {
        synchronized (TRAVA) {
            Context app = context.getApplicationContext();
            if (automaticoDevido(app)) {
                exportar(app);
            }
        }
    }

    public static void agendar(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
            return;
        }
        try {
            Context app = context.getApplicationContext();
            JobScheduler js = (JobScheduler) app.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null) {
                return;
            }
            Uri local = pasta(app);
            int f = frequencia(app);
            if (f == MANUAL || !temAcessoNaPasta(app, local)) {
                js.cancel(JOB_ID);
                return;
            }
            String assinatura = f + "|" + local;
            boolean existe = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
                    && js.getPendingJob(JOB_ID) != null;
            if (existe && assinatura.equals(preferencias(app).getString(K_AGENDA, ""))) {
                return;
            }
            JobInfo tarefa = new JobInfo.Builder(JOB_ID,
                    new android.content.ComponentName(app, TarefaExportacao.class))
                    .setPersisted(true)
                    .setPeriodic(intervalo(f))
                    .build();
            if (js.schedule(tarefa) == JobScheduler.RESULT_SUCCESS) {
                preferencias(app).edit().putString(K_AGENDA, assinatura).commit();
            }
        } catch (Exception ignored) {
        }
    }

    public static class TarefaExportacao extends JobService {
        @Override
        public boolean onStartJob(JobParameters params) {
            final Context app = getApplicationContext();
            new Thread(() -> {
                try {
                    executarSeVencido(app);
                } finally {
                    jobFinished(params, false);
                }
            }, "SuperMiMo-backup-job").start();
            return true;
        }

        @Override
        public boolean onStopJob(JobParameters params) {
            return true;
        }
    }

    // ==================== EXPORTAR ====================

    public static Resultado exportar(Context context) {
        synchronized (TRAVA) {
            Context app = context.getApplicationContext();
            SharedPreferences p = preferencias(app);
            p.edit().putLong(K_TENTATIVA, System.currentTimeMillis()).commit();
            try {
                Uri tree = pasta(app);
                if (!temAcessoNaPasta(app, tree)) {
                    return falha(app, "Escolha uma pasta ou autorize o acesso novamente.");
                }

                // A copia interna e um extra: se falhar, a exportacao continua.
                try {
                    BackupHelper.fazerBackup(app);
                } catch (Exception ignored) {
                }

                JSONObject foto = montarFotoAtual(app);
                JSONObject pacote = new JSONObject()
                        .put("formato", FORMATO)
                        .put("versao", 1)
                        .put("salvoEm", System.currentTimeMillis())
                        .put("dados", foto);

                String json = pacote.toString(2);
                validarPacote(json);

                Gravado arquivo = gravarNaPasta(app, tree, json);
                limparAntigoSePossivel(app, tree);

                p.edit().putLong(K_ULTIMA, System.currentTimeMillis())
                        .putString(K_ERRO, "").commit();

                return new Resultado(true,
                        "Arquivo: " + arquivo.nome
                                + (arquivo.aviso.isEmpty() ? "" : "\n\n" + arquivo.aviso));
            } catch (Exception e) {
                return falha(app, descreverFalha(e));
            }
        }
    }

    private static Resultado falha(Context c, String motivo) {
        preferencias(c).edit().putString(K_ERRO, motivo).commit();
        return new Resultado(false, motivo);
    }

    private static String descreverFalha(Exception e) {
        if (e instanceof SecurityException) {
            return "O Android não deu acesso à pasta. Escolha o local novamente.";
        }
        if (e instanceof IOException && e.getMessage() != null && !e.getMessage().isEmpty()) {
            return e.getMessage();
        }
        return "Não consegui exportar. Confira o acesso à pasta e o espaço livre.";
    }

    /**
     * Monta a copia a partir dos dados REAIS do app, lidos pelos proprios
     * componentes (SpaceStore e preferencias do MemoryStore) — nunca de
     * chaves de armazenamento chutadas.
     */
    private static JSONObject montarFotoAtual(Context c) throws Exception {
        SharedPreferences dados = c.getSharedPreferences("super_mimo", Context.MODE_PRIVATE);

        JSONObject foto = new JSONObject();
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

        String ativo = Space.ID_HUB;
        JSONArray espacosJson = new JSONArray();
        try {
            SpaceStore store = SpaceStore.get(c);
            List<Space> lista = store.listar();
            for (Space s : lista) {
                if (s == null) {
                    continue;
                }
                JSONObject o = new JSONObject();
                o.put("id", s.id == null ? "" : s.id);
                o.put("nome", s.nome == null ? "" : s.nome);
                o.put("icone", s.icone == null ? "" : s.icone);
                espacosJson.put(o);
            }
            String idAtivo = store.idAtivo();
            if (idAtivo != null && !idAtivo.isEmpty()) {
                ativo = idAtivo;
            }
        } catch (Exception ignored) {
        }
        foto.put("espaco_ativo", ativo);
        foto.put("espacos", espacosJson);

        JSONObject conversas = new JSONObject();
        for (String chave : dados.getAll().keySet()) {
            if (chave != null && chave.startsWith("chat_") && !chave.endsWith("_bak")) {
                String valor = dados.getString(chave, "");
                conversas.put(chave, valor == null || valor.isEmpty() ? "[]" : valor);
            }
        }
        foto.put("conversas", conversas);
        return foto;
    }

    private static void validarPacote(String json) throws Exception {
        JSONObject raiz = new JSONObject(json);
        if (!FORMATO.equals(raiz.optString("formato")) || raiz.optInt("versao", 0) != 1) {
            throw new IOException("Este arquivo não tem o formato de backup do Super MiMo.");
        }
        JSONObject dados = raiz.optJSONObject("dados");
        JSONObject conversas = dados == null ? null : dados.optJSONObject("conversas");
        JSONArray espacos = dados == null ? null : dados.optJSONArray("espacos");
        if (conversas == null || espacos == null) {
            throw new IOException("Os dados da cópia estão incompletos.");
        }
        for (int i = 0; i < espacos.length(); i++) {
            if (!(espacos.opt(i) instanceof JSONObject)) {
                throw new IOException("Um espaço da cópia está inválido.");
            }
        }
        java.util.Iterator<String> chaves = conversas.keys();
        while (chaves.hasNext()) {
            Object bruto = conversas.opt(chaves.next());
            if (!(bruto instanceof String)) {
                throw new IOException("Uma conversa da cópia está inválida.");
            }
            new JSONArray((String) bruto);
        }
    }

    // ==================== SUBSTITUIR O ARQUIVO ====================

    private static Gravado gravarNaPasta(Context c, Uri tree, String json) throws Exception {
        SharedPreferences p = preferencias(c);
        ContentResolver cr = c.getContentResolver();

        Uri pastaDoc = DocumentsContract.buildDocumentUriUsingTree(
                tree, DocumentsContract.getTreeDocumentId(tree));

        Documento atual = arquivoAtual(c, tree);
        Documento interrompido = arquivoEmGravacao(c, tree);

        if (interrompido != null && (atual == null || !atual.uri.equals(interrompido.uri))) {
            if (ehBackupValido(c, interrompido.uri)) {
                if (atual == null || !ehBackupValido(c, atual.uri)) {
                    if (registrarAtual(c, interrompido)) {
                        atual = interrompido;
                    }
                } else {
                    apagarDocumento(c, interrompido.uri);
                }
            } else if (atual != null && ehBackupValido(c, atual.uri)) {
                apagarDocumento(c, interrompido.uri);
            }
        }

        if (atual == null) {
            atual = procurarPorNome(cr, tree, NOME_ARQUIVO);
            if (atual != null) {
                String conhecido = p.getString(K_ARQUIVO, "");
                if (!atual.uri.toString().equals(conhecido)) {
                    throw new IOException("Já existe " + NOME_ARQUIVO
                            + " nesta pasta. Escolha outro local para não substituir "
                            + "um arquivo que não foi configurado aqui.");
                }
            }
        }

        Uri novo = DocumentsContract.createDocument(cr, pastaDoc, MIME_JSON, NOME_ARQUIVO);
        if (novo == null) {
            throw new IOException("O serviço da pasta não permitiu criar o arquivo.");
        }
        if (!pertence(novo, tree)) {
            apagarDocumento(c, novo);
            throw new IOException("O serviço da pasta devolveu um destino diferente do escolhido.");
        }

        String nomeNovo = nomeDoArquivo(cr, novo);
        if (nomeNovo == null) {
            nomeNovo = NOME_ARQUIVO;
        }

        p.edit().putString(K_NOVO, novo.toString())
                .putString(K_NOVO_PASTA, tree.toString()).commit();

        try {
            escreverEConferir(cr, novo, json);
        } catch (Exception e) {
            apagarDocumento(c, novo);
            p.edit().remove(K_NOVO).remove(K_NOVO_PASTA).commit();
            throw e;
        }

        String aviso = "";

        if (atual == null) {
            if (!registrarAtual(c, new Documento(novo, nomeNovo))) {
                throw new IOException("Não consegui registrar o arquivo exportado.");
            }
        } else {
            boolean salvo = p.edit()
                    .putString(K_ARQUIVO, novo.toString())
                    .putString(K_NOME, nomeNovo)
                    .putString(K_ANTIGO, atual.uri.toString())
                    .putString(K_ANTIGO_PASTA, tree.toString())
                    .remove(K_NOVO).remove(K_NOVO_PASTA).commit();
            if (!salvo) {
                throw new IOException("Não consegui registrar o arquivo exportado.");
            }
            if (!apagarDocumento(c, atual.uri)) {
                aviso = "O serviço da pasta não deixou remover a versão anterior. "
                        + "Confira os arquivos da pasta.";
            } else {
                p.edit().remove(K_ANTIGO).remove(K_ANTIGO_PASTA).commit();
            }
        }

        if (!NOME_ARQUIVO.equalsIgnoreCase(nomeNovo)) {
            try {
                Uri renomeado = DocumentsContract.renameDocument(cr, novo, NOME_ARQUIVO);
                if (renomeado != null && pertence(renomeado, tree)) {
                    String nomeRenomeado = nomeDoArquivo(cr, renomeado);
                    if (nomeRenomeado != null) {
                        registrarAtual(c, new Documento(renomeado, nomeRenomeado));
                        nomeNovo = nomeRenomeado;
                    }
                }
            } catch (Exception ignored) {
            }
        }

        return new Gravado(nomeNovo, aviso);
    }

    private static boolean registrarAtual(Context c, Documento doc) {
        return preferencias(c).edit()
                .putString(K_ARQUIVO, doc.uri.toString())
                .putString(K_NOME, doc.nome)
                .remove(K_NOVO).remove(K_NOVO_PASTA)
                .commit();
    }

    private static Documento arquivoAtual(Context c, Uri tree) {
        return lerDocumentoConfigurado(c, tree, K_ARQUIVO);
    }

    private static Documento arquivoEmGravacao(Context c, Uri tree) {
        return lerDocumentoConfigurado(c, tree, K_NOVO);
    }

    private static Documento lerDocumentoConfigurado(Context c, Uri tree, String chave) {
        String valor = preferencias(c).getString(chave, "");
        if (valor == null || valor.isEmpty()) {
            return null;
        }
        try {
            Uri uri = Uri.parse(valor);
            if (!pertence(uri, tree)) {
                return null;
            }
            String nome = nomeDoArquivo(c.getContentResolver(), uri);
            return nome == null ? null : new Documento(uri, nome);
        } catch (Exception e) {
            return null;
        }
    }

    private static void limparAntigoSePossivel(Context c, Uri tree) {
        SharedPreferences p = preferencias(c);
        String valor = p.getString(K_ANTIGO, "");
        String pastaAntiga = p.getString(K_ANTIGO_PASTA, "");
        if (valor == null || valor.isEmpty() || !tree.toString().equals(pastaAntiga)) {
            return;
        }
        try {
            Uri uri = Uri.parse(valor);
            Documento atual = arquivoAtual(c, tree);
            if (atual != null && !atual.uri.equals(uri) && apagarDocumento(c, uri)) {
                p.edit().remove(K_ANTIGO).remove(K_ANTIGO_PASTA).commit();
            }
        } catch (Exception ignored) {
        }
    }

    private static Documento procurarPorNome(ContentResolver cr, Uri tree, String nome) throws Exception {
        Uri pastaDoc = DocumentsContract.buildDocumentUriUsingTree(
                tree, DocumentsContract.getTreeDocumentId(tree));
        Uri filhos = DocumentsContract.buildChildDocumentsUriUsingTree(
                tree, DocumentsContract.getTreeDocumentId(tree));
        try (Cursor cursor = cr.query(filhos, new String[]{
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                OpenableColumns.DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE
        }, null, null, null)) {
            if (cursor == null) {
                throw new IOException("O serviço da pasta não deixou conferir os arquivos.");
            }
            while (cursor.moveToNext()) {
                String encontrado = cursor.getString(1);
                String mime = cursor.getString(2);
                if (nome.equals(encontrado)
                        && !DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                    return new Documento(
                            DocumentsContract.buildDocumentUriUsingTree(pastaDoc, cursor.getString(0)),
                            encontrado);
                }
            }
        }
        return null;
    }

    private static String nomeDoArquivo(ContentResolver cr, Uri uri) {
        try (Cursor cursor = cr.query(uri, new String[]{OpenableColumns.DISPLAY_NAME},
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getString(0);
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static boolean pertence(Uri documento, Uri tree) {
        try {
            return documento != null && DocumentsContract.isTreeUri(tree)
                    && DocumentsContract.getTreeDocumentId(tree)
                    .equals(DocumentsContract.getTreeDocumentId(documento));
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean apagarDocumento(Context c, Uri uri) {
        try {
            return DocumentsContract.deleteDocument(c.getContentResolver(), uri);
        } catch (Exception e) {
            return false;
        }
    }

    // ==================== LEITURA E CONFERENCIA ====================

    private static void escreverEConferir(ContentResolver cr, Uri uri, String json) throws Exception {
        byte[] bytes = json.getBytes("UTF-8");
        try (OutputStream out = cr.openOutputStream(uri, "rwt")) {
            if (out == null) {
                throw new IOException("O serviço da pasta não abriu o arquivo para escrita.");
            }
            out.write(bytes);
            out.flush();
        }
        String lido = lerTexto(cr, uri);
        if (!json.replace("\r\n", "\n").equals(lido.replace("\r\n", "\n"))) {
            throw new IOException("O arquivo não passou pela conferência depois da gravação.");
        }
        validarPacote(lido);
    }

    private static boolean ehBackupValido(Context c, Uri uri) {
        try {
            validarPacote(lerTexto(c.getContentResolver(), uri));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static String lerTexto(ContentResolver cr, Uri uri) throws Exception {
        try (InputStream in = cr.openInputStream(uri);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (in == null) {
                throw new IOException("Não foi possível abrir o arquivo.");
            }
            byte[] buffer = new byte[8192];
            int total = 0;
            int n;
            while ((n = in.read(buffer)) != -1) {
                total += n;
                if (total > MAX_ARQUIVO) {
                    throw new IOException("O arquivo é grande demais para esta operação.");
                }
                out.write(buffer, 0, n);
            }
            return out.toString("UTF-8");
        }
    }

    // ==================== PAINEL DA TELA DE AJUSTES ====================

    /**
     * Controla o botao "Exportar backup" (Ajustes) e os atalhos da tela inicial.
     * Todo o fluxo e no visual do app: nada de dialogs padrao do Android.
     */
    public static final class Painel {

        private final AppCompatActivity activity;
        private final Button btnExportar;
        private final ActivityResultLauncher<Uri> seletorDePasta;
        private final ExecutorService executor = Executors.newSingleThreadExecutor();

        private int frequenciaPendente = -1;
        private boolean exportarAposEscolher = false;
        private boolean ocupado = false;
        private boolean fechado = false;

        public Painel(AppCompatActivity activity) {
            this.activity = activity;
            btnExportar = activity.findViewById(R.id.btnExportBackup);
            seletorDePasta = activity.registerForActivityResult(
                    new ActivityResultContracts.OpenDocumentTree(), this::aoEscolherPasta);
            if (btnExportar != null) {
                btnExportar.setOnClickListener(v -> abrirMenuExportacao());
            }
        }

        public void atualizar() {
            // Mantido por compatibilidade com a SettingsActivity.
        }

        public void fechar() {
            fechado = true;
            executor.shutdown();
        }

        /** Menu principal do botao "Exportar backup": "agora" ou "programar". */
        public void abrirMenuExportacao() {
            if (ocupado || fechado || activity.isFinishing() || activity.isDestroyed()) {
                return;
            }

            StringBuilder info = new StringBuilder();
            info.append("Pasta: ").append(nomeDaPasta(activity));
            info.append("\nAutomático: ").append(nomeDaFrequencia(frequencia(activity)));
            if (ultimaExportacao(activity) > 0L) {
                info.append("\nÚltima exportação: ").append(formatarData(ultimaExportacao(activity)));
            }

            DialogHelper.mostrar(activity)
                    .icone(R.drawable.ic_backup_export)
                    .titulo("Exportar backup")
                    .mensagem("Escolha uma opção.\n\n" + info)
                    .lista(new String[]{"Exportar agora", "Programar exportação"}, which -> {
                        if (which == 0) {
                            exportarAgora();
                        } else {
                            abrirMenuProgramacao();
                        }
                    })
                    .negativo("Fechar", null)
                    .exibir();
        }

        /** Programacao: escolher pasta, desligar, diaria ou semanal. */
        public void abrirMenuProgramacao() {
            if (ocupado || fechado || activity.isFinishing() || activity.isDestroyed()) {
                return;
            }

            StringBuilder info = new StringBuilder();
            info.append("Automático agora: ").append(nomeDaFrequencia(frequencia(activity)));
            info.append("\nPasta: ").append(nomeDaPasta(activity));
            info.append("\n\nO arquivo é sempre o mesmo: o MiMo salva por cima do anterior.");

            DialogHelper.mostrar(activity)
                    .icone(R.drawable.ic_backup_shield)
                    .titulo("Programar exportação")
                    .mensagem(info.toString())
                    .lista(new String[]{
                            "Escolher pasta de destino",
                            "Somente quando eu tocar",
                            "Todo dia",
                            "Toda semana"
                    }, which -> {
                        if (which == 0) {
                            pedirPasta(-1, false);
                        } else if (which == 1) {
                            aplicarFrequencia(MANUAL);
                        } else if (which == 2) {
                            if (!temAcesso(activity)) {
                                pedirPasta(DIARIA, false);
                            } else {
                                aplicarFrequencia(DIARIA);
                            }
                        } else {
                            if (!temAcesso(activity)) {
                                pedirPasta(SEMANAL, false);
                            } else {
                                aplicarFrequencia(SEMANAL);
                            }
                        }
                    })
                    .negativo("Fechar", null)
                    .exibir();
        }

        private void aplicarFrequencia(int f) {
            definirFrequencia(activity, f);
            if (f == MANUAL) {
                DialogHelper.mostrar(activity)
                        .icone(R.drawable.ic_backup_shield)
                        .titulo("Exportação automática desligada")
                        .mensagem("O botão \"Exportar backup → Exportar agora\" continua funcionando normalmente.")
                        .positivo("Entendi", null)
                        .exibir();
            } else {
                DialogHelper.mostrar(activity)
                        .icone(R.drawable.ic_backup_shield)
                        .titulo("Exportação programada")
                        .mensagem("Frequência: " + nomeDaFrequencia(f)
                                + "\nPasta: " + nomeDaPasta(activity)
                                + "\n\nO Android pode adiar a tarefa para economizar bateria. "
                                + "Quando você abrir o MiMo, ele confere se a exportação está atrasada.")
                        .positivo("Entendi", null)
                        .exibir();
            }
        }

        private void exportarAgora() {
            if (!temAcesso(activity)) {
                pedirPasta(-1, true);
            } else {
                executarComFeedback();
            }
        }

        private void pedirPasta(int frequenciaDepois, boolean exportarDepois) {
            frequenciaPendente = frequenciaDepois;
            exportarAposEscolher = exportarDepois;
            try {
                seletorDePasta.launch(null);
            } catch (Exception e) {
                frequenciaPendente = -1;
                exportarAposEscolher = false;
                DialogHelper.mostrar(activity)
                        .icone(R.drawable.ic_backup_export)
                        .titulo("Não consegui abrir o seletor de pastas")
                        .mensagem("O Android não abriu o seletor. Tente novamente em alguns segundos.")
                        .positivo("Entendi", null)
                        .exibir();
            }
        }

        private void aoEscolherPasta(Uri uri) {
            int depois = frequenciaPendente;
            boolean exportar = exportarAposEscolher;
            frequenciaPendente = -1;
            exportarAposEscolher = false;

            if (uri == null || fechado || activity.isFinishing() || activity.isDestroyed()) {
                return;
            }

            if (!definirPasta(activity, uri)) {
                DialogHelper.mostrar(activity)
                        .icone(R.drawable.ic_backup_export)
                        .titulo("Sem acesso à pasta")
                        .mensagem("O Android não concedeu acesso de leitura e escrita. "
                                + "Escolha outra pasta, de preferência no armazenamento do aparelho.")
                        .positivo("Entendi", null)
                        .exibir();
                return;
            }

            if (depois >= 0) {
                definirFrequencia(activity, depois);
            }

            if (exportar) {
                executarComFeedback();
            } else if (depois >= 0) {
                aplicarFrequencia(depois);
            } else {
                DialogHelper.mostrar(activity)
                        .icone(R.drawable.ic_backup_shield)
                        .titulo("Pasta guardada")
                        .mensagem("Pasta: " + nomeDaPasta(activity))
                        .positivo("Entendi", null)
                        .exibir();
            }
        }

        private void executarComFeedback() {
            if (ocupado || fechado) {
                return;
            }
            ocupado = true;
            executor.execute(() -> {
                Resultado resultado = exportar(activity);
                activity.runOnUiThread(() -> {
                    ocupado = false;
                    if (fechado || activity.isFinishing() || activity.isDestroyed()) {
                        return;
                    }
                    if (resultado.ok) {
                        DialogHelper.mostrar(activity)
                                .icone(R.drawable.ic_backup_shield)
                                .titulo("Backup exportado")
                                .mensagem(resultado.mensagem
                                        + "\nPasta: " + nomeDaPasta(activity)
                                        + "\n\nO arquivo anterior foi substituído pelo novo.")
                                .positivo("Fechar", null)
                                .exibir();
                    } else {
                        DialogHelper.mostrar(activity)
                                .icone(R.drawable.ic_backup_export)
                                .titulo("Não consegui exportar")
                                .mensagem(resultado.mensagem
                                        + "\n\nNada do que já existe foi apagado.")
                                .positivo("Tentar de novo", this::executarComFeedback)
                                .negativo("Fechar", null)
                                .exibir();
                    }
                });
            });
        }
    }
}
