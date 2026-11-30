package com.ndonozo.servicioturnosreservas.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Habilita las tareas {@code @Scheduled} (el barrido de procesos vencidos, ADR-0014). */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
