package com.example.proyecto_iotelito.ui.taxi;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.proyecto_iotelito.R;
import com.example.proyecto_iotelito.data.TaxiBenefitPolicy;
import com.example.proyecto_iotelito.model.Hotel;
import com.example.proyecto_iotelito.model.Reserva;
import com.example.proyecto_iotelito.model.taxi.BeneficioTaxi;
import com.google.android.material.button.MaterialButton;

import java.util.Arrays;
import java.util.List;

public class BeneficioTaxiActivity extends AppCompatActivity {

    public static final String EXTRA_RESERVA_ID = "extra_reserva_id";

    private Reserva reserva;
    private Hotel hotel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_beneficio_taxi);

        int reservaId = getIntent().getIntExtra(EXTRA_RESERVA_ID, -1);
        com.example.proyecto_iotelito.data.ClientDataLoader.reserva(
                this,
                reservaId,
                (value, loadedHotel) -> {
                    reserva = value;
                    hotel = loadedHotel;
                    if (!TaxiBenefitPolicy.puedeSolicitar(reserva, hotel)) {
                        Toast.makeText(this, getString(R.string.taxi_requisito_estadia, TaxiBenefitPolicy.texto(hotel)), Toast.LENGTH_LONG).show();
                        finish();
                        return;
                    }

                    TextView tvDescripcion = findViewById(R.id.tv_desc_taxi_gratuito);
                    tvDescripcion.setText(
                            getString(R.string.desc_taxi_gratuito_dinamico, hotel.name, TaxiBenefitPolicy.texto(hotel)));

                    setupBeneficiosList();
                    MaterialButton btnSolicitar = findViewById(R.id.btn_solicitar_taxi);
                    MaterialButton btnNoGracias = findViewById(R.id.btn_no_gracias);

                    btnSolicitar.setOnClickListener(
                            v -> {
                                Intent intent = new Intent(this, SolicitudTaxiActivity.class);
                                intent.putExtra(SolicitudTaxiActivity.EXTRA_RESERVA_ID, reserva.id);
                                startActivity(intent);
                            });

                    btnNoGracias.setOnClickListener(v -> finish());
                });
    }

    private void setupBeneficiosList() {
        RecyclerView rvBeneficios = findViewById(R.id.rv_beneficios_taxi);
        rvBeneficios.setLayoutManager(new LinearLayoutManager(this));
        rvBeneficios.setNestedScrollingEnabled(false);
        rvBeneficios.setAdapter(new BeneficioTaxiAdapter(createStaticBenefits()));
    }

    private List<BeneficioTaxi> createStaticBenefits() {
        return Arrays.asList(
                new BeneficioTaxi(textoAeropuertoCiudad(hotel), R.drawable.ic_check),
                new BeneficioTaxi(
                        "Seguimiento en mapa en tiempo real y cierre con código QR",
                        R.drawable.ic_check));
    }

    private String textoAeropuertoCiudad(Hotel h) {
        String ciudad = h == null ? "" : ((h.city == null ? "" : h.city) + " " + (h.address == null ? "" : h.address))
                .toLowerCase(java.util.Locale.ROOT);
        if (ciudad.contains("arequipa")) {
            return "Válido para salidas al Aeropuerto Alfredo Rodríguez Ballón";
        }
        if (ciudad.contains("cusco") || ciudad.contains("cuzco")) {
            return "Válido para salidas al Aeropuerto Alejandro Velasco Astete";
        }
        if (ciudad.contains("trujillo")) {
            return "Válido para salidas al Aeropuerto Carlos Martínez de Pinillos";
        }
        if (ciudad.contains("paracas") || ciudad.contains("pisco") || ciudad.contains("ica")) {
            return "Válido para salidas al Aeropuerto Cap. FAP Renán Elías Olivera";
        }
        if (ciudad.contains("lima") || ciudad.contains("callao") || ciudad.contains("miraflores")
                || ciudad.contains("san isidro") || ciudad.contains("barranco")) {
            return "Válido para salidas al Aeropuerto Internacional Jorge Chávez";
        }
        return "Válido para traslados al aeropuerto de tu ciudad";
    }
}
