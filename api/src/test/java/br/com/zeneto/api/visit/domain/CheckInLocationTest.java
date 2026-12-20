package br.com.zeneto.api.visit.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CheckInLocationTest {

    /** Referências: um grau de meridiano mede 111.194,93 m e meia circunferência, 20.015.086,80 m (raio de 6.371 km). */
    @ParameterizedTest
    @CsvSource({
        "-23.561498, -46.655964, -23.561498, -46.655964, 0",
        "0, 0, 1, 0, 111194.93",
        "0, 0, 0, 1, 111194.93",
        "60, 0, 60, 1, 55595.0",            // longitude encolhe longe do equador
        "0, 179.9995, 0, -179.9995, 111.19", // atravessa a linha de data
        "0, 0, 0, 180, 20015086.80",
        "90, 0, -90, 0, 20015086.80"
    })
    void shouldCalculateGreatCircleDistance(double latitude, double longitude, double otherLatitude,
            double otherLongitude, double expectedMeters) {
        double distance = new CheckInLocation(latitude, longitude, null)
                .distanceInMetersTo(otherLatitude, otherLongitude);

        assertThat(distance).isCloseTo(expectedMeters, within(Math.max(0.01, expectedMeters * 0.0001)));
    }

    @ParameterizedTest
    @CsvSource({"-23.5, -46.6", "12.3, 45.6", "89.9, 0.1", "-67.89, 33.33"})
    void shouldNeverReturnNaNForAntipodes(double latitude, double longitude) {
        double distance = new CheckInLocation(latitude, longitude, null)
                .distanceInMetersTo(-latitude, longitude > 0 ? longitude - 180 : longitude + 180);

        assertThat(distance).isCloseTo(20_015_086.80, within(1.0));
    }
}
