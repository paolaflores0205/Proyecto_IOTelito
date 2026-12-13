package com.example.proyecto_iotelito.ui.taxista;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.proyecto_iotelito.R;
import com.google.android.material.materialswitch.MaterialSwitch;

/**
 * Pestaña "Perfil" del taxista: datos personales, vehículo verificado,
 * disponibilidad y accesos de cuenta. Contenido con datos de ejemplo;
 * la edición real llega en el siguiente incremento.
 */
public class PerfilTaxistaFragment extends Fragment {
    private TaxistaViewModel vm;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                              @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_perfil_taxista, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        com.example.proyecto_iotelito.model.auth.AuthenticatedUser usuario =
                com.example.proyecto_iotelito.data.SessionRepository.obtener(requireContext());
        String nombre = usuario == null || usuario.getDisplayName() == null ? "" : usuario.getDisplayName().trim();
        TextView tvNombre = view.findViewById(R.id.tv_nombre_taxista);
        TextView tvAvatar = view.findViewById(R.id.tv_avatar_inicial);
        tvNombre.setText(nombre.isEmpty() ? "Taxista" : nombre);
        tvAvatar.setText(nombre.isEmpty() ? "T" : nombre.substring(0, 1).toUpperCase(java.util.Locale.ROOT));
        ((TextView) view.findViewById(R.id.tv_rating)).setText("—");

        bindRow(view, R.id.row_dni, R.string.taxi_label_dni, "—");
        bindRow(view, R.id.row_telefono, R.string.taxi_label_telefono, "—");
        bindRow(view, R.id.row_correo, R.string.taxi_label_correo, usuario == null ? "" : usuario.getEmail());

        bindRow(view, R.id.row_modelo, R.string.taxi_label_modelo, "—");
        bindRow(view, R.id.row_placa, R.string.taxi_label_placa, "—");
        bindRow(view, R.id.row_color, R.string.taxi_label_color, "—");

        vm=new androidx.lifecycle.ViewModelProvider(requireActivity()).get(TaxistaViewModel.class);
        view.findViewById(R.id.row_dni).setVisibility(View.GONE);
        vm.repo.perfil.observe(getViewLifecycleOwner(),p->{
            if (p == null) return;
            String nombreApi = (p.optString("nombres", "") + " " + p.optString("apellidos", "")).trim();
            if (nombreApi.isEmpty()) nombreApi = p.optString("nombre", "").trim();
            if (!nombreApi.isEmpty()) {
                tvNombre.setText(nombreApi);
                tvAvatar.setText(nombreApi.substring(0, 1).toUpperCase(java.util.Locale.ROOT));
            }
            org.json.JSONObject car=p.optJSONObject("vehiculo");
            ((TextView)view.findViewById(R.id.tv_rating)).setText("★ "+p.optDouble("calificacion"));
            bindRow(view,R.id.row_telefono,R.string.taxi_label_telefono,p.optString("telefono"));
            bindRow(view,R.id.row_correo,R.string.taxi_label_correo,p.optString("correo"));
            if (car != null) {
                bindRow(view,R.id.row_modelo,R.string.taxi_label_modelo,car.optString("marca")+" "+car.optString("modelo")+" ("+car.optInt("anio")+")");
                bindRow(view,R.id.row_placa,R.string.taxi_label_placa,car.optString("placa"));
                bindRow(view,R.id.row_color,R.string.taxi_label_color,car.optString("color"));
            }
        });
        ConductorUi.disponibilidad(this,view,R.id.switch_disponibilidad_perfil,R.id.tv_estado_disponibilidad_perfil,vm);
        View avisos=view.findViewById(R.id.taxista_row_avisos);
        ((ImageView)avisos.findViewById(R.id.iv_icono)).setImageResource(R.drawable.ic_notifications);
        ((TextView)avisos.findViewById(R.id.tv_label)).setText(R.string.taxista_local_avisos);
        avisos.setOnClickListener(v->new TaxistaAvisosSheet().show(getParentFragmentManager(),"taxista_avisos"));

        View rowEditarFoto = view.findViewById(R.id.row_editar_foto);
        ((ImageView) rowEditarFoto.findViewById(R.id.iv_icono)).setImageResource(R.drawable.ic_edit);
        ((TextView) rowEditarFoto.findViewById(R.id.tv_label)).setText(R.string.taxi_menu_editar_foto);
        rowEditarFoto.setOnClickListener(v ->
                startActivity(new Intent(getActivity(), EditarFotoTaxistaActivity.class)));


        view.findViewById(R.id.tv_cerrar_sesion).setOnClickListener(v -> {
            TaxistaLocationService.stop(requireContext());
            com.example.proyecto_iotelito.data.SessionRepository.cerrar(requireContext());
            startActivity(new Intent(requireContext(), com.example.proyecto_iotelito.ui.auth.LoginActivity.class)
                    .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        });
    }

    @Override public void onResume(){super.onResume();if(vm!=null)ConductorUi.foto(this,requireView(),vm);}
    @Override public void onHiddenChanged(boolean hidden){super.onHiddenChanged(hidden);if(!hidden&&vm!=null&&getView()!=null)ConductorUi.foto(this,requireView(),vm);}

    private void bindRow(View parent, int rowId, int labelRes, String value) {
        View row = parent.findViewById(rowId);
        ((TextView) row.findViewById(R.id.tv_label)).setText(labelRes);
        ((TextView) row.findViewById(R.id.tv_value)).setText(value);
    }
}
