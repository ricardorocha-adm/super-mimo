package com.supermimo.app;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationManager;
import android.os.Handler;
import android.os.Looper;

import androidx.core.content.ContextCompat;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Descobre onde o usuario esta, usando o GPS do proprio celular.
 * Depois transforma a coordenada no nome da cidade.
 * Se nao conseguir, avisa a tela com carinho, sem travar nada.
 */
public class LocationHelper {

    public interface LocationListener {
        void onLocation(double latitude, double longitude, String cidade);
        void onError(String erro);
    }

    private static final ExecutorService executor = Executors.newSingleThreadExecutor();
    private static final Handler main = new Handler(Looper.getMainLooper());

    /** O usuario ja deu permissao de localizacao? */
    public static boolean temPermissao(Context context) {
        int fino = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION);
        int grosso = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION);
        return fino == PackageManager.PERMISSION_GRANTED
                || grosso == PackageManager.PERMISSION_GRANTED;
    }

    /** Pega a ultima localizacao conhecida e descobre o nome da cidade. */
    public static void buscarLocalizacao(Context context, LocationListener listener) {
        if (!temPermissao(context)) {
            main.post(() -> listener.onError("Sem permissão de localização."));
            return;
        }

        executor.execute(() -> {
            try {
                LocationManager lm = (LocationManager)
                        context.getSystemService(Context.LOCATION_SERVICE);

                Location melhor = null;

                String[] provedores = {
                        LocationManager.GPS_PROVIDER,
                        LocationManager.NETWORK_PROVIDER,
                        LocationManager.PASSIVE_PROVIDER
                };

                for (String provedor : provedores) {
                    try {
                        if (!lm.isProviderEnabled(provedor)) {
                            continue;
                        }
                        Location l = lm.getLastKnownLocation(provedor);
                        if (l == null) {
                            continue;
                        }
                        if (melhor == null || l.getTime() > melhor.getTime()) {
                            melhor = l;
                        }
                    } catch (SecurityException | IllegalArgumentException ignored) {
                    }
                }

                if (melhor == null) {
                    main.post(() -> listener.onError("Não consegui encontrar sua posição agora."));
                    return;
                }

                final double lat = melhor.getLatitude();
                final double lon = melhor.getLongitude();
                final String cidade = descobrirCidade(context, lat, lon);

                main.post(() -> listener.onLocation(lat, lon, cidade));
            } catch (Exception e) {
                main.post(() -> listener.onError("Localização indisponível."));
            }
        });
    }

    /** Transforma coordenada em nome de cidade usando o Geocoder do Android. */
    private static String descobrirCidade(Context context, double latitude, double longitude) {
        try {
            if (!Geocoder.isPresent()) {
                return "";
            }
            Geocoder geocoder = new Geocoder(context, new Locale("pt", "BR"));
            List<Address> enderecos = geocoder.getFromLocation(latitude, longitude, 1);

            if (enderecos == null || enderecos.isEmpty()) {
                return "";
            }

            Address a = enderecos.get(0);
            String cidade = a.getLocality();

            if (cidade == null || cidade.isEmpty()) {
                cidade = a.getSubAdminArea();
            }
            if (cidade == null || cidade.isEmpty()) {
                cidade = a.getAdminArea();
            }

            String pais = a.getCountryName();

            if (cidade == null || cidade.isEmpty()) {
                return pais == null ? "" : pais;
            }
            if (pais == null || pais.isEmpty()) {
                return cidade;
            }
            return cidade + ", " + pais;
        } catch (Exception e) {
            return "";
        }
    }
}
