package no.nav.helsearbeidsgiver.inntektsmelding.innsending.ekstern

import io.kotest.core.spec.style.FunSpec
import io.kotest.datatest.withData
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.Inntekt
import no.nav.helsearbeidsgiver.utils.test.date.januar
import java.time.YearMonth

class ValideringsUtilsTest :
    FunSpec({
        val mottattInntekt =
            Inntekt(
                beloep = 50_000.0,
                inntektsdato = 24.januar,
                endringAarsaker = emptyList(),
            )

        context(Inntekt::validerInntektMotAordningen.name) {

            context("validering OK") {
                withData(
                    mapOf(
                        "inntekt innenfor feilmargin (over)" to List(2) { mottattInntekt.beloep }.plus(49_970.0),
                        "inntekt innenfor feilmargin (under)" to List(2) { mottattInntekt.beloep }.plus(50_030.0),
                        "inntekt innenfor feilmargin (stor spredning)" to listOf(10_000.0, 55_000.0, 85_000.0),
                        "blandet null og ikke-null innenfor feilmargin" to List(2) { mottattInntekt.beloep }.plus(null),
                    ),
                ) { aordningInntekter ->
                    val aordningInntektPerMaaned = aordningInntekter.tilAordningInntekt()

                    mottattInntekt.validerInntektMotAordningen(aordningInntektPerMaaned).shouldBeEmpty()
                }
            }

            context("valideringsfeil") {
                withData(
                    mapOf(
                        "inntekt over tillatt grense" to List(2) { mottattInntekt.beloep }.plus(49_969.0),
                        "inntekt under tillatt grense" to List(2) { mottattInntekt.beloep }.plus(50_031.0),
                        "blandet null og ikke-null utenfor feilmargin" to listOf(mottattInntekt.beloep, null, 49_979.0),
                        "alle a-ordninginntekter er null" to List(3) { null },
                        "tom aordninginntektsliste" to emptyList(),
                    ),
                ) { aordningInntekter ->
                    val aordningInntektPerMaaned = aordningInntekter.tilAordningInntekt()

                    val valideringsfeil = mottattInntekt.validerInntektMotAordningen(aordningInntektPerMaaned).firstOrNull().shouldNotBeNull()

                    valideringsfeil.feilkode shouldBe Feilkode.INNTEKT_AVVIKER_FRA_A_ORDNINGEN
                }
            }
        }
    })

private fun List<Double?>.tilAordningInntekt(): Map<YearMonth, Double?> =
    withIndex().associate {
        YearMonth.of(2017, 12 - it.index) to it.value
    }
