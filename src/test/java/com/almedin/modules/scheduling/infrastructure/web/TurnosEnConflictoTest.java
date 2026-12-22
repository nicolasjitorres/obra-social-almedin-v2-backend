package com.almedin.modules.scheduling.infrastructure.web;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.jwt.Claim;
import io.quarkus.test.security.jwt.JwtSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

/** Turnos que compiten por un horario y turnos que quedan afuera cuando el horario cambia. */
@QuarkusTest
@TestSecurity(user = "admin@almedin.com", roles = "ADMIN")
@JwtSecurity(claims = {@Claim(key = "userId", value = "1")})
class TurnosEnConflictoTest {

    private static final List<String> HORAS = List.of(
            "09:00:00", "09:30:00", "10:00:00", "10:30:00", "11:00:00", "11:30:00", "12:00:00", "12:30:00");

    @Test
    void dosPedidosALaVez_soloUnoConsigueElTurno() throws Exception {
        long primero = afiliado();
        long segundo = afiliado();
        long especialista = especialistaConHorario();

        try (AutoCloseableExecutor hilos = new AutoCloseableExecutor(2)) {
            for (String hora : HORAS) {
                CyclicBarrier largada = new CyclicBarrier(2);
                Future<Response> a = hilos.enviar(() -> { largada.await(); return pedir(primero, especialista, hora); });
                Future<Response> b = hilos.enviar(() -> { largada.await(); return pedir(segundo, especialista, hora); });
                List<Response> respuestas = List.of(a.get(), b.get());

                assertThat(respuestas).extracting(Response::statusCode).as("turno de las " + hora)
                        .containsExactlyInAnyOrder(201, 400);
                assertThat(respuestas).filteredOn(r -> r.statusCode() == 400)
                        .extracting(r -> r.jsonPath().getString("message"))
                        .containsExactly("El horario seleccionado ya está ocupado");
            }
        }
    }

    @Test
    void turnoCancelado_vuelveAEstarLibre() {
        long afiliado = afiliado();
        long especialista = especialistaConHorario();

        long id = pedir(afiliado, especialista, "09:00:00").then().statusCode(201).extract().jsonPath().getLong("id");
        given().contentType(ContentType.JSON).body("{\"reason\":\"viaje\",\"cancelledBy\":\"SPECIALIST\"}")
                .patch("/api/appointments/" + id + "/cancel").then().statusCode(200);

        pedir(afiliado, especialista, "09:00:00").then().statusCode(201);
    }

    @Test
    void achicarElHorario_cancelaLosTurnosQueQuedanAfuera() {
        long afiliado = afiliado();
        long especialista = especialistaConHorario();
        LocalDate lunes = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        long adentro = reservar(afiliado, especialista, lunes, "09:00:00");
        long afuera = reservar(afiliado, especialista, lunes, "12:30:00");
        long horario = given().get("/api/schedules/specialist/" + especialista).then().statusCode(200).extract().jsonPath().getLong("[0].id");

        given().contentType(ContentType.JSON).body("""
                {"specialistId":%d,"dayOfWeek":"LUNES","startTime":"09:00:00","endTime":"12:00:00","slotDuration":30}
                """.formatted(especialista)).put("/api/schedules/" + horario).then().statusCode(200);

        assertThat(estado(adentro)).isEqualTo("CONFIRMADA");
        assertThat(estado(afuera)).isEqualTo("CANCELADA");
    }

    private static long reservar(long afiliado, long especialista, LocalDate fecha, String hora) {
        return crear("/api/appointments", """
                {"affiliateId":%d,"specialistId":%d,"date":"%s","startTime":"%s","type":"CONSULTA"}
                """.formatted(afiliado, especialista, fecha, hora));
    }

    private static String estado(long turno) {
        return given().get("/api/appointments/" + turno).then().statusCode(200).extract().jsonPath().getString("status");
    }

    private static Response pedir(long afiliado, long especialista, String hora) {
        return given().contentType(ContentType.JSON).body("""
                {"affiliateId":%d,"specialistId":%d,"date":"2027-03-08","startTime":"%s","type":"CONSULTA"}
                """.formatted(afiliado, especialista, hora)).post("/api/appointments");
    }

    private static long afiliado() {
        return crear("/api/affiliates", """
                {"firstName":"Ana","lastName":"Paz","dni":"%s","email":"%s","healthInsuranceCode":"%s","password":"password123"}
                """.formatted(dni(), mail(), UUID.randomUUID()));
    }

    private static long especialistaConHorario() {
        long id = crear("/api/specialists", """
                {"firstName":"Luis","lastName":"Sosa","dni":"%s","email":"%s","speciality":"CARDIOLOGIA","address":"Centro","password":"password123"}
                """.formatted(dni(), mail()));
        crear("/api/schedules", """
                {"specialistId":%d,"dayOfWeek":"LUNES","startTime":"09:00:00","endTime":"13:00:00","slotDuration":30}
                """.formatted(id));
        return id;
    }

    private static long crear(String ruta, String cuerpo) {
        return given().contentType(ContentType.JSON).body(cuerpo).post(ruta).then().statusCode(201).extract().jsonPath().getLong("id");
    }

    private static String dni() {
        return String.valueOf(20_000_000 + Math.floorMod(UUID.randomUUID().hashCode(), 9_000_000));
    }

    private static String mail() {
        return UUID.randomUUID() + "@prueba.com";
    }

    private record AutoCloseableExecutor(ExecutorService hilos) implements AutoCloseable {
        AutoCloseableExecutor(int cantidad) { this(Executors.newFixedThreadPool(cantidad)); }
        Future<Response> enviar(Callable<Response> tarea) { return hilos.submit(tarea); }
        @Override public void close() { hilos.shutdownNow(); }
    }
}
