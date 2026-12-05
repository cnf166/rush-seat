
package com.rushseat.infrastructure.config;

import com.rushseat.business.application.port.output.EventRepository;
import com.rushseat.business.application.port.output.ReservationRepository;
import com.rushseat.business.application.port.output.TicketTypeRepository;
import com.rushseat.business.application.port.output.UserRepository;
import com.rushseat.business.application.usecase.reservation.CreateReservationService;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
public class ReservationUseCaseConfig {

	@Bean
	public Clock applicationClock() {
		return Clock.systemUTC();
	}

	@Bean
	public CreateReservationService createReservationService(
			UserRepository userRepository,
			EventRepository eventRepository,
			TicketTypeRepository ticketTypeRepository,
			ReservationRepository reservationRepository,
			Clock clock
	) {
		return new CreateReservationService(
				userRepository,
				eventRepository,
				ticketTypeRepository,
				reservationRepository,
				clock
		);
	}
}
