package br.com.zeneto.api.store.controller;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.zeneto.api.config.CheckInProperties;
import br.com.zeneto.api.store.dto.CheckInSettingsResponse;
import org.junit.jupiter.api.Test;

class CheckInSettingsControllerTest {

    @Test
    void shouldReturnConfiguredDefaultRadius() {
        CheckInSettingsController controller = new CheckInSettingsController(new CheckInProperties(250));

        assertThat(controller.find()).isEqualTo(new CheckInSettingsResponse(250, 50, 1000));
    }
}
