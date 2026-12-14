package com.example.proyecto_iotelito.ui.superadmin.usuarios;

import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.*;
import com.example.proyecto_iotelito.R;
import com.example.proyecto_iotelito.data.SessionRepository;
import com.example.proyecto_iotelito.data.superadmin.SuperadminFormValidation;
import com.example.proyecto_iotelito.data.taxiapi.*;
import com.example.proyecto_iotelito.model.auth.*;
import com.google.firebase.auth.FirebaseAuth;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import org.json.*;
import java.util.*;

/** Listado y cambio de estado del contrato de taxis; no actualiza MySQL/Firebase por separado. */
public class TaxistasAdminActivity extends AppCompatActivity {
    public static final String EXTRA_EMAIL="taxista_email";
    private final List<JSONObject> rows=new ArrayList<>();
    private final DriverAdapter adapter=new DriverAdapter();
    private TextView status; private MaterialButton refresh;
    private MaterialAutoCompleteTextView filter;
    private boolean busy; private int generation; private String uid; private String state;
    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved); setContentView(R.layout.activity_superadmin_taxistas);
        AuthenticatedUser user=SessionRepository.obtener(this);
        if(user==null || user.getRole()!=UserRole.SUPERADMIN || user.getUid()==null) { finish();return; }
        uid=user.getUid();
        ((com.google.android.material.appbar.MaterialToolbar)findViewById(R.id.toolbar)).setNavigationOnClickListener(v->finish());
        status=findViewById(R.id.tv_taxi_admin_status); refresh=findViewById(R.id.btn_taxi_admin_refresh);
        filter=findViewById(R.id.actv_taxi_admin_filter);
        String[] labels={"Todas las solicitudes","Pendientes","Aprobadas","Rechazadas"};
        String[] values={null,"PENDIENTE","APROBADO","RECHAZADO"};
        filter.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_dropdown_item_1line,labels));
        filter.setText(labels[0],false);
        filter.setOnItemClickListener((p,v,pos,id)->{state=values[pos];load();});
        refresh.setOnClickListener(v->load());
        RecyclerView list=findViewById(R.id.rv_taxi_admin);list.setLayoutManager(new LinearLayoutManager(this));list.setAdapter(adapter);
        if(TaxiApis.fake()) ((TextView)findViewById(R.id.tv_taxi_admin_notice)).setText(
                "Modo de prueba: datos en memoria de esta instalación. Los conductores aparecen tras entrar con su cuenta de taxista. Los cambios no modifican cuentas reales ni se comparten con otro celular.");
        load();
    }
    private boolean sameSession() {
        return !isFinishing() && FirebaseAuth.getInstance().getCurrentUser()!=null
                && uid.equals(FirebaseAuth.getInstance().getCurrentUser().getUid());
    }
    private void busy(boolean value) {
        busy = value;
        refresh.setEnabled(!value);
        filter.setEnabled(!value);
        ViewGroup box = findViewById(R.id.container_taxi_admin);
        if (value) com.example.proyecto_iotelito.ui.common.LoadingOverlay.mostrar(box, "Cargando taxistas…");
        else com.example.proyecto_iotelito.ui.common.LoadingOverlay.ocultar(box);
        adapter.notifyDataSetChanged();
    }
    private void load() {
        if(busy || !sameSession()) return;
        busy(true);status.setText("Consultando taxistas…");int ticket=++generation;
        TaxiTasks.run(this,()->TaxiApis.get(this).listarTaxistas(state),result->{
            if(!sameSession() || ticket!=generation) return;
            rows.clear();JSONArray array=result.optJSONArray("taxistas");String email=getIntent().getStringExtra(EXTRA_EMAIL);
            if(array!=null)for(int i=0;i<array.length();i++) {
                JSONObject row=array.optJSONObject(i);
                if(row!=null && (email==null || email.equalsIgnoreCase(row.optString("correo"))))rows.add(row);
            }
            busy(false);status.setText(rows.isEmpty()?"No hay taxistas para esta consulta. Verifica su registro y vinculación en el panel web.":rows.size()+" taxistas encontrados");
        },error->{if(sameSession() && ticket==generation){rows.clear();busy(false);status.setText(error+". Pulsa Actualizar lista para reintentar.");}});
    }
    private void confirm(JSONObject row) {
        if(busy || !sameSession())return;
        boolean active=!row.optBoolean("activo");
        View dialogView=getLayoutInflater().inflate(R.layout.dialog_superadmin_deactivate_reason,null);
        com.google.android.material.textfield.TextInputLayout til=dialogView.findViewById(R.id.til_reason);
        til.setHint("Motivo de desactivación");
        EditText reason=dialogView.findViewById(R.id.et_reason);
        MaterialAlertDialogBuilder builder=new MaterialAlertDialogBuilder(this)
                .setTitle(active?"Activar taxista":"Desactivar taxista")
                .setMessage("Se actualizará su habilitación mediante el servicio de taxis.")
                .setNegativeButton("Cancelar",null).setPositiveButton("Confirmar",null);
        if(!active)builder.setView(dialogView);
        androidx.appcompat.app.AlertDialog dialog=builder.show();
        dialog.getButton(-1).setOnClickListener(v->{
            String why=reason.getText()==null?"":reason.getText().toString().trim();
            String error=active?null:SuperadminFormValidation.reason(why);
            if(error!=null){com.example.proyecto_iotelito.ui.common.ErrorCampo.mostrar(reason, error);reason.requestFocus();return;}
            dialog.dismiss();busy(true);status.setText("Actualizando taxista…");
            TaxiTasks.run(this,()->TaxiApis.get(this).cambiarActivoTaxista(row.optLong("id"),active,why),updated->{
                if(!sameSession())return;busy(false);load();
            },message->{if(sameSession()){busy(false);status.setText(message);}});
        });
        if(dialog.getWindow()!=null){
            dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
    }
    private class DriverAdapter extends RecyclerView.Adapter<DriverHolder> {
        @Override public DriverHolder onCreateViewHolder(ViewGroup parent,int type) {
            return new DriverHolder(getLayoutInflater().inflate(R.layout.item_superadmin_taxista_api,parent,false));
        }
        @Override public int getItemCount(){return rows.size();}
        @Override public void onBindViewHolder(DriverHolder holder,int position) {
            JSONObject row=rows.get(position);boolean active=row.optBoolean("activo");
            String solicitud = row.optString("estadoSolicitud");
            String nombre = (row.optString("nombres")+" "+row.optString("apellidos")).trim();
            ((TextView)holder.itemView.findViewById(R.id.tv_taxi_admin_name)).setText(nombre.isEmpty() ? "Taxista" : nombre);
            TextView tvIni = holder.itemView.findViewById(R.id.tv_taxi_admin_initials);
            if (tvIni != null) {
                String[] partes = nombre.split("\\s+");
                String ini = nombre.isEmpty() ? "TX"
                        : (partes.length >= 2 ? ("" + partes[0].charAt(0) + partes[1].charAt(0))
                        : partes[0].substring(0, Math.min(2, partes[0].length())));
                tvIni.setText(ini.toUpperCase(Locale.ROOT));
            }
            ((TextView)holder.itemView.findViewById(R.id.tv_taxi_admin_details)).setText(row.optString("correo"));
            TextView badge = holder.itemView.findViewById(R.id.tv_taxi_admin_badge);
            if (badge != null) {
                int bgColor, fgColor;
                String label;
                if (active) {
                    label = "Activo"; bgColor = R.color.io_success_bg; fgColor = R.color.io_success_text;
                } else if ("APROBADO".equals(solicitud)) {
                    label = "Inactivo"; bgColor = R.color.io_tag_bg; fgColor = R.color.io_text_secondary;
                } else if ("RECHAZADO".equals(solicitud)) {
                    label = "Rechazado"; bgColor = R.color.io_danger_bg; fgColor = R.color.io_danger_text;
                } else {
                    label = "Pendiente"; bgColor = R.color.io_warning_bg; fgColor = R.color.io_warning_text;
                }
                badge.setText(label);
                badge.setTextColor(getColor(fgColor));
                badge.setBackgroundTintList(android.content.res.ColorStateList.valueOf(getColor(bgColor)));
            }
            MaterialButton action=holder.itemView.findViewById(R.id.btn_taxi_admin_toggle);
            boolean canToggle = active || "APROBADO".equals(solicitud);
            if (active) {
                action.setText("Desactivar");
            } else if ("APROBADO".equals(solicitud)) {
                action.setText("Activar");
            } else if ("RECHAZADO".equals(solicitud)) {
                action.setText("Rechazado (panel web)");
            } else {
                action.setText("Pendiente · aprobar en web");
            }
            action.setEnabled(!busy && canToggle);
            action.setAlpha(canToggle ? 1.0f : 0.55f);
            action.setOnClickListener(v->confirm(row));
        }
    }
    private static class DriverHolder extends RecyclerView.ViewHolder {DriverHolder(View item){super(item);}}
}
