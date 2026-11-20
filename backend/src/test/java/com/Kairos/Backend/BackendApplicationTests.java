package com.Kairos.Backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// Banco em memória: o teste nunca toca no banco de desenvolvimento (backend/data/kairos),
// que fica travado enquanto o backend está rodando.
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:teste-contexto;MODE=PostgreSQL")
class BackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
