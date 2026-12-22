-- Dos pedidos simultáneos podían quedarse con el mismo turno: los dos leían "libre" antes de que el otro guardara.
-- La base pasa a ser la que decide. Un turno cancelado no cuenta, así el horario vuelve a estar disponible.

-- Si ya hay turnos repetidos, se conserva el primero que se pidió.
UPDATE appointments a
SET status = 'CANCELADA', cancelled_by = 'SYSTEM', cancellation_reason = 'Turno duplicado'
WHERE a.status <> 'CANCELADA'
  AND EXISTS (
    SELECT 1 FROM appointments b
    WHERE b.specialist_id = a.specialist_id AND b.date = a.date AND b.start_time = a.start_time
      AND b.status <> 'CANCELADA' AND b.id < a.id
  );

CREATE UNIQUE INDEX uq_turno_activo
    ON appointments (specialist_id, date, start_time)
    WHERE status <> 'CANCELADA';
