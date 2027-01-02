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
import android.widget.TextView;
import android.widget.Toast;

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
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Exportacao do Super MiMo para uma pasta escolhida pelo usuario.
 *
 * A copia interna continua no BackupHelper. Esta classe cuida do arquivo
 * externo, da substituicao segura e da tentativa de exportacao programada.
 * A escrita usa o seletor do Android, sem pedir acesso ao armazenamento inteiro.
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

    /** Guarda a pasta e pede ao Android acesso persistente de leitura e escrita. */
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

            // Uma pasta nova nao reutiliza automaticamente o arquivo da pasta anterior.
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

    /** Confere se a permissao da pasta ainda e valida. */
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

    /** Nome amigavel da pasta, quando o provedor permite consulta-lo. */
    public static String nomeDaPasta(Context context) {
        Context app = context.getApplicationContext();
        Uri uri = pasta(app);
        if (uri == null) {
            return "Nenhuma pasta escolhida";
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
        return "Pasta escolhida";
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

    // ==================== AUTOMATICO ====================

    /**
     * Verifica o prazo ao abrir o app. A thread faz a gravacao fora da tela principal.
     */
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

    /** Reagenda a tarefa quando a configuracao muda ou o app abre. */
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
            // Mesmo se o sistema recusar a tarefa, o MiMo confere o prazo ao abrir.
        }
    }

    /** Tarefa do Android. O sistema decide quando e se pode executá-la. */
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

    /** Gera a copia atual, grava no destino e confere o arquivo lido de volta. */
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

                // A copia interna e atualizada quando possivel, mas o arquivo
                // externo e montado a partir dos dados atuais, nao da copia anterior.
                BackupHelper.fazerBackup(app);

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
                        "Backup exportado: " + arquivo.nome
                                + (arquivo.aviso.isEmpty() ? "" : "\n" + arquivo.aviso));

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

    /** Le o estado atual dos dados, inclusive as conversas de todos os espacos. */
    private static JSONObject montarFotoAtual(Context c) throws Exception {
        SpaceStore.get(c).listar();

        SharedPreferences dados = c.getSharedPreferences("super_mimo", Context.MODE_PRIVATE);
        SharedPreferences espacos = c.getSharedPreferences("super_mimo_spaces", Context.MODE_PRIVATE);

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

        JSONObject conversas = new JSONObject();
        for (String chave : dados.getAll().keySet()) {
            if (chave != null && chave.startsWith("chat_") && !chave.endsWith("_bak")) {
                String texto = dados.getString(chave, "");
                conversas.put(chave, texto == null || texto.isEmpty() ? "[]" : texto);
            }
        }

        foto.put("conversas", conversas);
        foto.put("espacos", espacos.getString("espacos", ""));
        foto.put("espaco_ativo", espacos.getString("espaco_ativo", Space.ID_HUB));
        return foto;
    }

    /** Confere a estrutura antes de gravar e depois de ler o arquivo do provedor. */
    private static void validarPacote(String json) throws Exception {
        JSONObject raiz = new JSONObject(json);

        if (!FORMATO.equals(raiz.optString("formato")) || raiz.optInt("versao", 0) != 1) {
            throw new IOException("Este arquivo não tem o formato de backup do Super MiMo.");
        }

        JSONObject dados = raiz.optJSONObject("dados");
        JSONObject conversas = dados == null ? null : dados.optJSONObject("conversas");
        Object espacos = dados == null ? null : dados.opt("espacos");

        if (conversas == null || !(espacos instanceof String)) {
            throw new IOException("Os dados da cópia estão incompletos.");
        }

        new JSONArray((String) espacos);

        java.util.Iterator<String> chaves = conversas.keys();
        while (chaves.hasNext()) {
            Object bruto = conversas.opt(chaves.next());
            if (!(bruto instanceof String)) {
                throw new IOException("Uma conversa da cópia está inválida.");
            }

            JSONArray mensagens = new JSONArray((String) bruto);
            for (int i = 0; i < mensagens.length(); i++) {
                Object item = mensagens.opt(i);
                if (!(item instanceof JSONObject)) {
                    throw new IOException("Uma mensagem da cópia está inválida.");
                }
                JSONObject m = (JSONObject) item;
                Object papel = m.opt("role");
                Object texto = m.opt("text");
                Object horario = m.opt("timestamp");

                if (!("user".equals(papel) || "assistant".equals(papel))
                        || !(texto instanceof String)
                        || (horario != null && !(horario instanceof Number))) {
                    throw new IOException("Uma mensagem da cópia está inválida.");
                }
            }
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

        // Recupera o registro de uma gravacao interrompida, se ela chegou ao fim.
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
            // O arquivo antigo so sai do registro depois que o novo foi conferido.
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
                aviso = "O Android não deixou remover a versão anterior. Confira os arquivos da pasta.";
            } else {
                p.edit().remove(K_ANTIGO).remove(K_ANTIGO_PASTA).commit();
            }
        }

        // Muitos provedores permitem voltar ao nome sugerido depois de apagar o antigo.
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
                // O arquivo continua valido com o nome que o provedor escolheu.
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
            if (atual != null && !atual.uri.equals(uri)
                    && apagarDocumento(c, uri)) {
                p.edit().remove(K_ANTIGO).remove(K_ANTIGO_PASTA).commit();
            }
        } catch (Exception ignored) {
        }
    }

    /** Procura na pasta. Uma falha de consulta nao e tratada como arquivo ausente. */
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
                    String id = cursor.getString(0);
                    return new Documento(
                            DocumentsContract.buildDocumentUriUsingTree(pastaDoc, id),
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

    /** Controla apenas os novos elementos do cartao; a copia interna fica separada. */
    public static final class Painel {

        private final AppCompatActivity activity;
        private final TextView txtEstado, txtPasta, txtAgenda;
        private final Button btnExportar, btnProgramar;
        private final ActivityResultLauncher<Uri> seletorDePasta;
        private final ExecutorService executor = Executors.newSingleThreadExecutor();

        private int frequenciaPendente = -1;
        private boolean ocupado = false;
        private boolean fechado = false;

        public Painel(AppCompatActivity activity) {
            this.activity = activity;

            txtEstado = activity.findViewById(R.id.txtExportStatus);
            txtPasta = activity.findViewById(R.id.txtExportFolder);
            txtAgenda = activity.findViewById(R.id.txtExportSchedule);
            btnExportar = activity.findViewById(R.id.btnExportBackup);
            btnProgramar = activity.findViewById(R.id.btnProgramBackup);

            seletorDePasta = activity.registerForActivityResult(
                    new ActivityResultContracts.OpenDocumentTree(), this::aoEscolherPasta);

            if (btnExportar != null) {
                btnExportar.setOnClickListener(v -> aoTocarExportar());
            }
            if (btnProgramar != null) {
                btnProgramar.setOnClickListener(v -> abrirProgramacao());
            }

            atualizar();
        }

        public void atualizar() {
            if (fechado) {
                return;
            }

            if (txtPasta != null) {
                if (temAcesso(activity)) {
                    txtPasta.setText("Pasta: " + nomeDaPasta(activity));
                } else if (pasta(activity) != null) {
                    txtPasta.setText("Acesso à pasta pendente. Escolha o local novamente.");
                } else {
                    txtPasta.setText("Nenhuma pasta escolhida");
                }
            }

            if (txtAgenda != null) {
                txtAgenda.setText("Exportação automática: "
                        + nomeDaFrequencia(frequencia(activity)));
            }

            if (txtEstado != null && !ocupado) {
                String texto;
                long ultima = ultimaExportacao(activity);
                String erro = ultimoErro(activity);

                if (ultima > 0L) {
                    texto = "Última exportação: " + formatar(ultima);
                } else {
                    texto = "Ainda não exportado para arquivo";
                }

                if (erro != null && !erro.isEmpty()) {
                    texto += "\nÚltima tentativa: " + erro;
                }
                txtEstado.setText(texto);
            }

            if (btnExportar != null) {
                btnExportar.setEnabled(!ocupado);
                btnExportar.setAlpha(ocupado ? 0.55f : 1f);
            }
            if (btnProgramar != null) {
                btnProgramar.setEnabled(!ocupado);
                btnProgramar.setAlpha(ocupado ? 0.55f : 1f);
            }
        }

        public void fechar() {
            fechado = true;
            executor.shutdown();
        }

        private void aoTocarExportar() {
            if (ocupado || fechado) {
                return;
            }
            if (!temAcesso(activity)) {
                escolherPasta(-1);
            } else {
                executarExportacao();
            }
        }

        private void escolherPasta(int frequenciaDepois) {
            frequenciaPendente = frequenciaDepois;
            try {
                seletorDePasta.launch(null);
            } catch (Exception e) {
                frequenciaPendente = -1;
                mostrar("Não consegui abrir o seletor de pastas do Android.");
            }
        }

        private void aoEscolherPasta(Uri uri) {
            int depois = frequenciaPendente;
            frequenciaPendente = -1;

            if (uri == null || fechado) {
                return;
            }
            if (!definirPasta(activity, uri)) {
                mostrar("O Android não concedeu acesso de leitura e escrita. Tente outra pasta.");
                atualizar();
                return;
            }

            if (depois >= 0) {
                definirFrequencia(activity, depois);
            }
            executarExportacao();
        }

        private void executarExportacao() {
            if (ocupado || fechado) {
                return;
            }

            ocupado = true;
            if (txtEstado != null) {
                txtEstado.setText("Exportando e conferindo o arquivo…");
            }
            atualizar();

            executor.execute(() -> {
                Resultado resultado = exportar(activity);
                activity.runOnUiThread(() -> {
                    ocupado = false;
                    if (fechado || activity.isFinishing() || activity.isDestroyed()) {
                        return;
                    }
                    atualizar();
                    mostrar(resultado.mensagem);
                });
            });
        }

        private void abrirProgramacao() {
            DialogHelper.mostrar(activity)
                    .icone(R.drawable.ic_backup_shield)
                    .titulo("Programar exportação")
                    .mensagem("Escolha a frequência. A tentativa pode ocorrer com o app fechado, "
                            + "mas o Android pode adiá-la.\n\nAtual: "
                            + nomeDaFrequencia(frequencia(activity)) + ".")
                    .lista(new String[]{
                            "Escolher pasta de exportação",
                            "Somente quando eu tocar",
                            "Diária",
                            "Semanal"
                    }, which -> {
                        if (which == 0) {
                            escolherPasta(-1);
                            return;
                        }

                        int nova = which == 1 ? MANUAL : which == 2 ? DIARIA : SEMANAL;
                        if (nova != MANUAL && !temAcesso(activity)) {
                            escolherPasta(nova);
                            return;
                        }

                        definirFrequencia(activity, nova);
                        atualizar();
                        mostrar(nova == MANUAL
                                ? "Exportação automática desligada. O botão manual continua disponível."
                                : "Exportação programada: " + nomeDaFrequencia(nova) + ".");
                    })
                    .negativo("Fechar", null)
                    .exibir();
        }

        private void mostrar(String texto) {
            Toast.makeText(activity, texto, Toast.LENGTH_LONG).show();
        }

        private String formatar(long instante) {
            return new SimpleDateFormat("dd/MM 'às' HH:mm", new Locale("pt", "BR"))
                    .format(new Date(instante));
        }
    }
}
