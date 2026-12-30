@file:UseSerializers(OffsetDateTimeSerializer::class)

package no.nav.helsearbeidsgiver.inntektsmelding.api.hentselvbestemtim

import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.json.JsonElement
import no.nav.hag.simba.utils.felles.Tekst
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.Avsender
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.Inntektsmelding
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.Periode
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.Sykmeldt
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.skjema.ArbeidsforholdType
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.skjema.SkjemaAvsender
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.skjema.SkjemaInntektsmeldingSelvbestemt
import no.nav.helsearbeidsgiver.utils.json.serializer.OffsetDateTimeSerializer
import java.time.OffsetDateTime

@Serializable
data class HentSelvbestemtImResponseSuccess(
    val selvbestemtInntektsmelding: Inntektsmelding,
)

// TODO fjern overflødige felter 'success' og 'failure' etter overgangsperiode
@Serializable
data class HentSelvbestemtImResponseOvergang private constructor(
    val success: JsonElement? = null,
    val failure: JsonElement? = null,
    val sykmeldt: Sykmeldt,
    val avsender: Avsender,
    val sykmeldingsperioder: List<Periode>,
    val skjema: SkjemaInntektsmeldingSelvbestemt,
    val mottatt: OffsetDateTime,
) {
    companion object {
        fun fraInntektsmelding(
            inntektsmelding: Inntektsmelding,
            oldResponse: JsonElement,
        ): HentSelvbestemtImResponseOvergang? {
            val vedtaksperiodeId = inntektsmelding.vedtaksperiodeId
            val arbeidsforholdType =
                when (inntektsmelding.type) {
                    is Inntektsmelding.Type.Selvbestemt if vedtaksperiodeId != null -> ArbeidsforholdType.MedArbeidsforhold(vedtaksperiodeId)
                    is Inntektsmelding.Type.Fisker -> ArbeidsforholdType.Fisker
                    is Inntektsmelding.Type.Behandlingsdager -> ArbeidsforholdType.Behandlingsdager
                    is Inntektsmelding.Type.UtenArbeidsforhold -> ArbeidsforholdType.UtenArbeidsforhold
                    else -> null
                }
            val inntekt = inntektsmelding.inntekt

            return if (arbeidsforholdType != null && inntekt != null) {
                val sykmeldt =
                    inntektsmelding.sykmeldt.let {
                        when (inntektsmelding.type) {
                            is Inntektsmelding.Type.Fisker,
                            is Inntektsmelding.Type.UtenArbeidsforhold,
                            -> {
                                it.copy(navn = Tekst.UKJENT_NAVN)
                            }

                            else -> {
                                it
                            }
                        }
                    }

                HentSelvbestemtImResponseOvergang(
                    success = oldResponse,
                    sykmeldt = sykmeldt,
                    avsender = inntektsmelding.avsender,
                    sykmeldingsperioder = inntektsmelding.sykmeldingsperioder,
                    skjema =
                        SkjemaInntektsmeldingSelvbestemt(
                            selvbestemtId = inntektsmelding.type.id,
                            arbeidsforholdType = arbeidsforholdType,
                            sykmeldtFnr = inntektsmelding.sykmeldt.fnr,
                            avsender =
                                SkjemaAvsender(
                                    orgnr = inntektsmelding.avsender.orgnr,
                                    tlf = inntektsmelding.avsender.tlf,
                                ),
                            sykmeldingsperioder = inntektsmelding.sykmeldingsperioder,
                            agp = inntektsmelding.agp,
                            inntekt = inntekt,
                            naturalytelser = inntektsmelding.naturalytelser,
                            refusjon = inntektsmelding.refusjon,
                            flereArbeidsforhold = (inntektsmelding.type as? Inntektsmelding.Type.Selvbestemt)?.flereArbeidsforhold,
                        ),
                    mottatt = inntektsmelding.mottatt,
                )
            } else {
                null
            }
        }
    }
}
