package com.supermimo.app;

import android.app.Activity;
import android.content.Context;
import android.net.Uri;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Painel de exportacao do backup, no visual do app.
 *
 * Substitui o BackupExportHelper.Painel na parte de escolher a pasta, que
 * recusava pastas ja autorizadas pelo Android.
 *
 * A exportacao em si continua sendo feita pelo BackupExportHelper - aqui
 * ele e chamado por reflexao, para compilar mesmo se a visibilidade do
 * metodo mudar.
 */
public class ExportacaoPainel {

    private static final Locale PT_BR = new Locale("pt", "BR");

    private final AppCompatActivity activity;
    private final ActivityResultLauncher<Uri> seletorDePasta;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private boolean ocupado = false;
    private boolean fechado = false;
    private boolean exportarAoEscolher = false;

    public ExportacaoPainel(AppCompatActivity activity) {
        this.activity = activity;
        this.seletorDePasta = activity.registerForActivityResult(
                new ActivityResultContracts.OpenDocumentTree(), this::aoEscolherPasta);
    }

    public void fechar() {
        fechado = true;
        try { executor.shutdown(); } catch (Exception ignored) { }
    }

    // ==================== MENUS ====================

    public void abrirMenuExportacao() {
        if (ocupado || fechado || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        String info = "Pasta: " + PastaBackupHelper.nomeDaPasta(activity)
                + "\nAutomático: " + nomeDaFrequencia(frequenciaAtual())
                + "\nÚltima exportação: " + dataDaUltima();

        DialogHelper.mostrar(activity)
                .icone(R.drawable.ic_backup_export)
                .titulo("Exportar backup")
                .mensagem("Escolha uma opção.\n\n" + info)
                .lista(new String[]{"Exportar agora", "Programar exportação"}, which -> {
                    if (which == 0) exportarAgora();
                    else abrirMenuProgramacao();
                })
                .negativo("Fechar", null)
                .exibir();
    }

    public void abrirMenuProgramacao() {
        if (ocupado || fechado || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        String info = "Automático agora: " + nomeDaFrequencia(frequenciaAtual())
                + "\nPasta: " + PastaBackupHelper.nomeDaPasta(activity)
                + "\n\nO arquivo é sempre o mesmo: o MiMo salva por cima do anterior.";

        DialogHelper.mostrar(activity)
                .icone(R.drawable.ic_backup_shield)
                .titulo("Programar exportação")
                .mensagem(info)
                .lista(new String[]{
                        "Escolher pasta de destino",
                        "Somente quando eu tocar",
                        "Todo dia",
                        "Toda semana"
                }, which -> {
                    if (which == 0) {
                        pedirPasta(false);
                    } else if (which == 1) {
                        aplicarFrequencia(0);
                    } else if (which == 2) {
                        if (!PastaBackupHelper.temAcesso(activity)) pedirPasta(false);
                        else aplicarFrequencia(1);
                    } else {
                        if (!PastaBackupHelper.temAcesso(activity)) pedirPasta(false);
                        else aplicarFrequencia(2);
                    }
                })
                .negativo("Fechar", null)
                .exibir();
    }

    // ==================== FLUXO ====================

    private void exportarAgora() {
        if (!PastaBackupHelper.temAcesso(activity)) {
            pedirPasta(true);
        } else {
            executarComFeedback();
        }
    }

    private void pedirPasta(boolean exportarDepois) {
        exportarAoEscolher = exportarDepois;
        try {
            seletorDePasta.launch(null);
        } catch (Exception e) {
            exportarAoEscolher = false;
            DialogHelper.mostrar(activity)
                    .icone(R.drawable.ic_backup_export)
                    .titulo("Não consegui abrir o seletor de pastas")
                    .mensagem("O Android não abriu o seletor. Tente novamente em alguns segundos.")
                    .positivo("Entendi", null)
                    .exibir();
        }
    }

    private void aoEscolherPasta(Uri uri) {
        boolean exportar = exportarAoEscolher;
        exportarAoEscolher = false;

        if (uri == null || fechado || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }

        PastaBackupHelper.Guardado r = PastaBackupHelper.guardar(activity, uri);

        if (!r.ok) {
            DialogHelper.mostrar(activity)
                    .icone(R.drawable.ic_backup_export)
                    .titulo("Sem acesso à pasta")
                    .mensagem(r.motivo)
                    .positivo("Entendi", null)
                    .exibir();
            return;
        }

        if (exportar) {
            executarComFeedback();
        } else {
            DialogHelper.mostrar(activity)
                    .icone(R.drawable.ic_backup_shield)
                    .titulo("Pasta guardada")
                    .mensagem("Pasta: " + PastaBackupHelper.nomeDaPasta(activity))
                    .positivo("Entendi", null)
                    .exibir();
        }
    }

    private void aplicarFrequencia(int f) {
        try {
            Method m = BackupExportHelper.class.getDeclaredMethod(
                    "definirFrequencia", Context.class, int.class);
            m.setAccessible(true);
            m.invoke(null, (Context) activity, f);
        } catch (Exception ignored) {
        }
        String nome = nomeDaFrequencia(f);
        DialogHelper.mostrar(activity)
                .icone(R.drawable.ic_backup_shield)
                .titulo(f == 0 ? "Exportação automática desligada" : "Exportação programada")
                .mensagem(f == 0
                        ? "O botão \"Exportar backup → Exportar agora\" continua funcionando normalmente."
                        : "Frequência: " + nome
                                + "\nPasta: " + PastaBackupHelper.nomeDaPasta(activity)
                                + "\n\nO Android pode adiar a tarefa para economizar bateria. "
                                + "Quando você abrir o MiMo, ele confere se a exportação está atrasada.")
                .positivo("Entendi", null)
                .exibir();
    }

    private void executarComFeedback() {
        if (ocupado || fechado) {
            return;
        }
        ocupado = true;
        executor.execute(() -> {
            boolean ok = false;
            String mensagem = "Não foi possível exportar agora.";
            try {
                Method m = BackupExportHelper.class.getDeclaredMethod("exportar", Context.class);
                m.setAccessible(true);
                Object resultado = m.invoke(null, (Context) activity);
                if (resultado != null) {
                    java.lang.reflect.Field fOk = resultado.getClass().getField("ok");
                    java.lang.reflect.Field fMsg = resultado.getClass().getField("mensagem");
                    ok = fOk.getBoolean(resultado);
                    Object m2 = fMsg.get(resultado);
                    if (m2 != null) mensagem = String.valueOf(m2);
                }
            } catch (Exception e) {
                mensagem = "Falha ao exportar: " + e.getClass().getSimpleName();
            }

            final boolean fimOk = ok;
            final String fimMsg = mensagem;

            activity.runOnUiThread(() -> {
                ocupado = false;
                if (fechado || activity.isFinishing() || activity.isDestroyed()) {
                    return;
                }
                if (fimOk) {
                    DialogHelper.mostrar(activity)
                            .icone(R.drawable.ic_backup_shield)
                            .titulo("Backup exportado")
                            .mensagem(fimMsg
                                    + "\nPasta: " + PastaBackupHelper.nomeDaPasta(activity)
                                    + "\n\nO arquivo anterior foi substituído pelo novo.")
                            .positivo("Fechar", null)
                            .exibir();
                } else {
                    DialogHelper.mostrar(activity)
                            .icone(R.drawable.ic_backup_export)
                            .titulo("Não consegui exportar")
                            .mensagem(fimMsg + "\n\nNada do que já existe foi apagado.")
                            .positivo("Tentar de novo", this::executarComFeedback)
                            .negativo("Fechar", null)
                            .exibir();
                }
            });
        });
    }

    // ==================== APOIO ====================

    private int frequenciaAtual() {
        try {
            Method m = BackupExportHelper.class.getMethod("frequencia", Context.class);
            Object r = m.invoke(null, (Context) activity);
            if (r instanceof Integer) return (Integer) r;
        } catch (Exception ignored) {
        }
        return 0;
    }

    private String nomeDaFrequencia(int f) {
        if (f == 1) return "Todo dia";
        if (f == 2) return "Toda semana";
        return "Somente quando eu tocar";
    }

    private String dataDaUltima() {
        try {
            Method m = BackupExportHelper.class.getMethod("ultimaExportacao", Context.class);
            Object r = m.invoke(null, (Context) activity);
            if (r instanceof Long && (Long) r > 0L) {
                return new SimpleDateFormat("dd/MM/yyyy HH:mm", PT_BR).format(new Date((Long) r));
            }
        } catch (Exception ignored) {
        }
        return "nunca";
    }
}
