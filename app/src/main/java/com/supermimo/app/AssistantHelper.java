package com.supermimo.app;

import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

/**
 * Ajuda o usuario a transformar o Super MiMo no assistente digital do celular.
 * Primeiro tentamos o pedido oficial do Android. Se o aparelho nao aceitar,
 * mostramos o passo a passo e abrimos as configuracoes.
 */
public class AssistantHelper {

    public static final int REQUEST_ASSISTANT_ROLE = 4711;

    /** Pede ao Android para tornar o MiMo o assistente padrao. */
    public static void requestAssistantRole(Activity activity) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                RoleManager rm = (RoleManager) activity.getSystemService(Context.ROLE_SERVICE);
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
                    if (rm.isRoleHeld(RoleManager.ROLE_ASSISTANT)) {
                        Toast.makeText(activity,
                                "O Super MiMo já é o seu assistente digital.",
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    Intent intent = rm.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT);
                    activity.startActivityForResult(intent, REQUEST_ASSISTANT_ROLE);
                    return;
                }
            }
        } catch (Exception ignored) {
        }
        showManualInstructions(activity);
    }

    /** Passo a passo, caso o aparelho nao abra o pedido automatico. */
    public static void showManualInstructions(Activity activity) {
        new AlertDialog.Builder(activity)
                .setTitle("Definir o MiMo como assistente")
                .setMessage("No seu celular:\n\n"
                        + "1. Abra as Configurações\n"
                        + "2. Toque em Apps\n"
                        + "3. Toque em Apps padrão\n"
                        + "4. Toque em Assistente digital padrão\n"
                        + "5. Escolha Super MiMo\n\n"
                        + "Se o Super MiMo não aparecer nessa lista, "
                        + "feche e abra as Configurações novamente. "
                        + "Alguns aparelhos só mostram a opção depois de reiniciar.")
                .setPositiveButton("Abrir configurações", (d, w) -> openAssistantSettings(activity))
                .setNegativeButton("Fechar", null)
                .show();
    }

    /** Tenta abrir direto a tela de assistentes do aparelho. */
    public static void openAssistantSettings(Activity activity) {
        Intent[] tentativas = new Intent[] {
                new Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
                new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
                new Intent(Settings.ACTION_SETTINGS)
        };
        for (Intent i : tentativas) {
            try {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                activity.startActivity(i);
                return;
            } catch (Exception ignored) {
            }
        }
        Toast.makeText(activity, "Abra as Configurações do celular manualmente.",
                Toast.LENGTH_LONG).show();
    }
}
