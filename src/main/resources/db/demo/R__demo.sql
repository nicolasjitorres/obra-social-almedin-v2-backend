-- Datos de la demo pública. Se cargan solo con el perfil prod (ver application.properties).
-- Las cuentas son las que muestra la pantalla de ingreso; la contraseña de las dos es password1234.
INSERT INTO affiliates (first_name, last_name, dni, email, role, password, health_insurance_code)
VALUES ('John', 'Doe', '30111222', 'johndoe@mail.com', 'AFFILIATE', '$2a$12$XWM3zIAADrR6/7IJkVPf0eq0m2VhbZvc1Gu5.V.XEkLQX64UOgGbm', 'ALM-0001')
ON CONFLICT DO NOTHING;

INSERT INTO specialists (first_name, last_name, dni, email, role, password, speciality, address)
VALUES
    ('Ana', 'Gómez', '28111333', 'ana@email.com', 'SPECIALIST', '$2a$12$XWM3zIAADrR6/7IJkVPf0eq0m2VhbZvc1Gu5.V.XEkLQX64UOgGbm', 'CARDIOLOGIA', 'Belgrano 450'),
    ('Martín', 'Ledesma', '27111444', 'martin@email.com', 'SPECIALIST', '$2a$12$XWM3zIAADrR6/7IJkVPf0eq0m2VhbZvc1Gu5.V.XEkLQX64UOgGbm', 'MEDICINA_GENERAL', 'Av. Libertad 1200'),
    ('Lucía', 'Herrera', '29111555', 'lucia@email.com', 'SPECIALIST', '$2a$12$XWM3zIAADrR6/7IJkVPf0eq0m2VhbZvc1Gu5.V.XEkLQX64UOgGbm', 'DERMATOLOGIA', '9 de Julio 88')
ON CONFLICT DO NOTHING;

-- Atienden de lunes a viernes, así siempre hay turnos para reservar.
INSERT INTO schedules (specialist_id, day_of_week, start_time, end_time, slot_duration)
SELECT s.id, d.dia, TIME '09:00', TIME '13:00', 30
FROM specialists s
CROSS JOIN (VALUES ('LUNES'), ('MARTES'), ('MIERCOLES'), ('JUEVES'), ('VIERNES')) AS d(dia)
WHERE s.email IN ('ana@email.com', 'martin@email.com', 'lucia@email.com')
  AND NOT EXISTS (SELECT 1 FROM schedules x WHERE x.specialist_id = s.id);
