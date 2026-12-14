package com.example.proyecto_iotelito.data.hoteladmin;

import com.example.proyecto_iotelito.model.hoteladmin.ReservaAdmin;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Conversión y cálculos sin dependencia de Android ni datos de demostración. */
public final class HotelOperationsCodec {
    private HotelOperationsCodec() { }
    public static ReservaAdmin decode(String id, Map<String,Object> data, int hotelId, LocalDate today) {
        int number=((Number)data.get("id")).intValue();
        if(!id.equals(String.valueOf(number))||((Number)data.get("hotelId")).intValue()!=hotelId)
            throw new IllegalArgumentException("Reserva de otro hotel o ID inconsistente");
        LocalDate entrada=LocalDate.parse((String)data.get("fechaEntrada")),salida=LocalDate.parse((String)data.get("fechaSalida"));
        double total=((Number)data.get("precioTotal")).doubleValue();
        if(!entrada.isBefore(salida)||!Double.isFinite(total)||total<0)throw new IllegalArgumentException("Reserva inválida");
        String estado=(String)data.get("estado");
        if(!Arrays.asList("CONFIRMADA","ACTIVA","EN_CHECKOUT","FINALIZADA","COMPLETADA","CANCELADA","PENDIENTE_PAGO").contains(estado))throw new IllegalArgumentException("Estado inválido");
        if("CANCELADA".equals(estado)||"PENDIENTE_PAGO".equals(estado))return null;
        String codigo=String.valueOf(data.get("codigo"));
        String nombre=data.get("clientName") instanceof String?(String)data.get("clientName"):"Huésped · "+codigo;
        if(nombre.trim().isEmpty())nombre="Huésped · "+codigo;
        ReservaAdmin row=new ReservaAdmin(number,hotelId,nombre,"Documento no informado · "+codigo,
                String.valueOf(data.get("roomName"))+" · "+String.valueOf(data.get("roomNumber")),
                entrada+" — "+salida,(int)ChronoUnit.DAYS.between(entrada,salida),total,false,
                status(estado,entrada,salida,today),new ArrayList<>());
        row.fechaEntrada=entrada;row.fechaSalida=salida;
        Object ids=data.get("roomIds");row.cantidadHabitaciones=ids instanceof List?Math.max(1,((List<?>)ids).size()):1;
        if(ids instanceof List)for(Object roomId:(List<?>)ids)if(roomId instanceof Number)row.roomIds.add(((Number)roomId).intValue());
        if(data.get("roomNumber") instanceof String)row.roomNumber=(String)data.get("roomNumber");
        return row;
    }
    public static ReservaAdmin.EstadoCheckout status(String estado,LocalDate entrada,LocalDate salida,LocalDate hoy) {
        if(com.example.proyecto_iotelito.data.CheckoutPolicy.finalizada(estado))return ReservaAdmin.EstadoCheckout.FINALIZADA;
        if("EN_CHECKOUT".equals(estado)) return ReservaAdmin.EstadoCheckout.CHECKOUT_PENDIENTE;
        if(hoy.isBefore(entrada))return ReservaAdmin.EstadoCheckout.PROXIMA;

        return ReservaAdmin.EstadoCheckout.HOSPEDADO;
    }
    public static double total(double base,double extra) {
        if(!Double.isFinite(base)||!Double.isFinite(extra)||base<0||extra<0||extra>1000000
                ||java.math.BigDecimal.valueOf(extra).stripTrailingZeros().scale()>2)
            throw new IllegalArgumentException("El importe debe ser válido y tener como máximo dos decimales.");
        return base+extra;
    }
    /** Máximo de servicios distintos por cierre (límite de evaluación de las reglas de Firestore). */
    public static final int MAX_SERVICIOS=5;
    /** Un servicio adicional consumido en la estadía, guardado en hotelCheckouts.services. */
    public static final class ServiceLine {
        public final int serviceId;public final String name;public final double unitPrice;public final int quantity;
        public ServiceLine(int serviceId,String name,double unitPrice,int quantity){
            if(serviceId<=0||name==null||name.trim().isEmpty()||name.length()>160||!Double.isFinite(unitPrice)||unitPrice<0
                    ||unitPrice>100000||quantity<1||quantity>99)throw new IllegalArgumentException("Servicio consumido inválido.");
            this.serviceId=serviceId;this.name=name.trim();this.unitPrice=unitPrice;this.quantity=quantity;}
        public double amount(){return unitPrice*quantity;}
        public java.util.Map<String,Object> toMap(){java.util.Map<String,Object> m=new java.util.HashMap<>();
            m.put("serviceId",(long)serviceId);m.put("name",name);m.put("unitPrice",unitPrice);m.put("quantity",(long)quantity);m.put("amount",amount());return m;}
        /** Lee una línea guardada; null si no tiene el formato esperado. */
        public static ServiceLine from(Object raw){
            if(!(raw instanceof java.util.Map))return null;java.util.Map<?,?> m=(java.util.Map<?,?>)raw;
            try{return new ServiceLine(((Number)m.get("serviceId")).intValue(),(String)m.get("name"),
                    ((Number)m.get("unitPrice")).doubleValue(),((Number)m.get("quantity")).intValue());}
            catch(RuntimeException invalid){return null;}}
        public static List<ServiceLine> list(Object raw){List<ServiceLine> out=new java.util.ArrayList<>();
            if(raw instanceof List)for(Object item:(List<?>)raw){ServiceLine line=from(item);if(line!=null)out.add(line);}
            return out;}
    }
    /** Suma en el mismo orden que la regla de Firestore (servicesTotal debe coincidir exactamente). */
    public static double servicesTotal(List<ServiceLine> lines){double total=0;for(ServiceLine line:lines)total+=line.amount();return total;}
    public static final class Receipt {
        public final LocalDateTime time;public final double total;public final List<ServiceLine> services;
        public Receipt(LocalDateTime time,double total){this(time,total,java.util.Collections.emptyList());}
        public Receipt(LocalDateTime time,double total,List<ServiceLine> services){if(!Double.isFinite(total)||total<0)throw new IllegalArgumentException();
            this.time=time;this.total=total;this.services=java.util.Collections.unmodifiableList(new java.util.ArrayList<>(services));}
    }
    public static final class Report {
        public int bookings;public double income;public Double occupancy;public final double[] buckets=new double[4];
        /** Ingresos por servicio adicional del período, de menor a mayor (enunciado). */
        public final List<com.example.proyecto_iotelito.model.hoteladmin.ItemConsumo> serviceIncome=new java.util.ArrayList<>();
        public int servicesSold;
    }
    public static Report report(List<ReservaAdmin> reservas,List<Receipt> receipts,int rooms,LocalDate date,String period) {
        LocalDate start="DAY".equals(period)?date:"YEAR".equals(period)?date.withDayOfYear(1):date.withDayOfMonth(1);
        LocalDate end="DAY".equals(period)?start.plusDays(1):"YEAR".equals(period)?start.plusYears(1):start.plusMonths(1);
        long days=ChronoUnit.DAYS.between(start,end),nights=0;Report out=new Report();
        java.util.Map<String,Double> byService=new java.util.HashMap<>();
        for(ReservaAdmin row:reservas){
            if(row.fechaEntrada==null||row.fechaSalida==null)continue;
            if(!row.fechaEntrada.isBefore(start)&&row.fechaEntrada.isBefore(end))out.bookings++;
            LocalDate a=row.fechaEntrada.isAfter(start)?row.fechaEntrada:start,b=row.fechaSalida.isBefore(end)?row.fechaSalida:end;
            if(a.isBefore(b))nights+=ChronoUnit.DAYS.between(a,b)*row.cantidadHabitaciones;
        }
        if(rooms>0)out.occupancy=100.0*nights/(rooms*days);
        for(Receipt receipt:receipts){LocalDate d=receipt.time.toLocalDate();if(d.isBefore(start)||!d.isBefore(end))continue;
            out.income+=receipt.total;
            int bucket="DAY".equals(period)?receipt.time.getHour()/6:(int)(ChronoUnit.DAYS.between(start,d)*4/days);
            out.buckets[Math.min(3,bucket)]+=receipt.total;
            for(ServiceLine line:receipt.services){byService.merge(line.name,line.amount(),Double::sum);out.servicesSold+=line.quantity;}
        }
        byService.entrySet().stream().sorted(java.util.Map.Entry.comparingByValue())
                .forEach(e->out.serviceIncome.add(new com.example.proyecto_iotelito.model.hoteladmin.ItemConsumo(e.getKey(),e.getValue())));
        return out;
    }
}
