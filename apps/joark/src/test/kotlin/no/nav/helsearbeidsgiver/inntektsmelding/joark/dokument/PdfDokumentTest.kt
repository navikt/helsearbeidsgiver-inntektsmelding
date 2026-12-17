package no.nav.helsearbeidsgiver.inntektsmelding.joark.dokument

import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import no.nav.hag.simba.utils.felles.test.mock.mockFlereArbeidsforhold
import no.nav.hag.simba.utils.felles.test.mock.mockInntektsmeldingV1
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.Arbeidsgiverperiode
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.Bonus
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.Feilregistrert
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.Ferie
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.Ferietrekk
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.InntektEndringAarsak
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.Inntektsmelding
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.NyStilling
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.NyStillingsprosent
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.Nyansatt
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.Periode
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.Permisjon
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.Permittering
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.RedusertLoennIAgp
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.Refusjon
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.RefusjonEndring
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.SelvbestemtSituasjon
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.Sykefravaer
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.Tariffendring
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.VarigLoennsendring
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.api.AvsenderSystem
import no.nav.helsearbeidsgiver.domene.inntektsmelding.v1.tekst
import no.nav.helsearbeidsgiver.utils.test.date.desember
import no.nav.helsearbeidsgiver.utils.test.wrapper.genererGyldig
import no.nav.helsearbeidsgiver.utils.wrapper.Orgnr
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.text.PDFTextStripper
import org.junit.jupiter.api.Test
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class PdfDokumentTest {
    private val dag = 24.desember(2022)
    private val im = mockInntektsmeldingV1()
    private val endringAarsaker = endringAarsakMap().values.toList()

    @Test
    fun `betaler full lønn i arbeidsgiverperioden`() {
        writePDF(
            "ikke_refusjon_og_full_lønn_i_arbeidsgiverperioden",
            im.copy(
                agp =
                    im.agp.shouldNotBeNull().copy(
                        redusertLoennIAgp = null,
                    ),
                refusjon = null,
            ),
        )
    }

    @Test
    fun `betaler ikke full lønn i arbeidsgiverperioden`() {
        writePDF(
            "ikke_refusjon_og_ikke_full_lønn_i_arbeidsgiverperioden",
            im.copy(
                agp =
                    im.agp.shouldNotBeNull().copy(
                        redusertLoennIAgp =
                            RedusertLoennIAgp(
                                beloep = 5000.0,
                                begrunnelse = RedusertLoennIAgp.Begrunnelse.Permittering,
                            ),
                    ),
                refusjon = null,
            ),
        )
    }

    @Test
    fun `krever refusjon etter arbeidsgiverperioden`() {
        writePDF(
            "med_refusjon_og_full_lønn_arbeidsgiverperioden_opphører",
            im.copy(
                agp =
                    im.agp.shouldNotBeNull().copy(
                        redusertLoennIAgp = null,
                    ),
                refusjon =
                    Refusjon(
                        beloepPerMaaned = 25000.0,
                        endringer =
                            listOf(
                                RefusjonEndring(beloep = 0.0, startdato = dag.plusDays(3)),
                            ),
                    ),
            ),
        )
    }

    @Test
    fun `med refusjon og uten endringer`() {
        writePDF(
            "med_refusjon_og_full_lønn_arbeidsgiverperioden_oppnører_ikke",
            im.copy(
                agp =
                    im.agp.shouldNotBeNull().copy(
                        redusertLoennIAgp = null,
                    ),
                refusjon =
                    Refusjon(
                        beloepPerMaaned = 25000.0,
                        endringer = emptyList(),
                    ),
            ),
        )
    }

    @Test
    fun `med refusjon med endringer`() {
        writePDF(
            "med_refusjon_og_endringer_i_beloep",
            im.copy(
                agp =
                    im.agp.shouldNotBeNull().copy(
                        redusertLoennIAgp = null,
                    ),
                refusjon =
                    Refusjon(
                        beloepPerMaaned = 25000.0,
                        endringer =
                            listOf(
                                RefusjonEndring(140.0, dag.minusDays(4)),
                                RefusjonEndring(150.0, dag.minusDays(5)),
                                RefusjonEndring(160.0, dag.minusDays(6)),
                            ),
                    ),
            ),
        )
    }

    @Test
    fun `med langt virksomhetsnavn over flere linjer`() {
        val imLangNavn =
            im.copy(
                avsender =
                    im.avsender.copy(
                        orgNavn = "Blå Rød Grønn Blåbærebærekraftsvennligutendørsbedrift AS",
                    ),
            )
        val forventetInnhold = "Blå Rød Grønn${System.lineSeparator()}Blåbærebærekraftsvennligutendørsbedrift${System.lineSeparator()}AS"
        val pdfTekst = extractTextFromPdf(PdfDokument(imLangNavn).export())
        writePDF("med langt virksomhetsnavn over flere linjer", imLangNavn)
        assert(pdfTekst!!.contains(forventetInnhold))
    }

    @Test
    fun `med langt navn over flere linjer`() {
        val imLangNavn =
            im.copy(
                sykmeldt =
                    im.sykmeldt.copy(
                        navn = "Pippilotta Viktualia Rullegardina Krusemynte Efraimsdatter Langstrømpe",
                    ),
            )
        val forventetInnhold = "Pippilotta Viktualia Rullegardina${System.lineSeparator()}Krusemynte Efraimsdatter Langstrømpe"
        val pdfTekst = extractTextFromPdf(PdfDokument(imLangNavn).export())
        writePDF("med langt navn over flere linjer", imLangNavn)
        assert(pdfTekst!!.contains(forventetInnhold))
    }

    @Test
    fun `med langt innsendernavn med store bokstaver over flere linjer`() {
        val imLangNavn =
            im.copy(
                avsender =
                    im.avsender.copy(
                        navn = "ANNASENDER CAPSLOCKUMSEN TEKSTBREKKSON",
                    ),
            )
        val forventetInnhold = "ANNASENDER CAPSLOCKUMSEN${System.lineSeparator()}TEKSTBREKKSON"
        val pdfTekst = extractTextFromPdf(PdfDokument(imLangNavn).export())
        writePDF("med langt innsendernavn med store bokstaver over flere linjer", imLangNavn)
        assert(pdfTekst!!.contains(forventetInnhold))
    }

    @Test
    fun `med langt fulltnavn over flere linjer`() {
        val imLangNavn =
            im.copy(
                sykmeldt =
                    im.sykmeldt.copy(
                        navn = "Blå Rød Grønn BlåbærebærekraftsvennligutendørsNavn",
                    ),
            )
        val forventetInnhold = "Blå Rød Grønn${System.lineSeparator()}BlåbærebærekraftsvennligutendørsNavn"
        val pdfDok = PdfDokument(imLangNavn).export()
        val pdfTekst = extractTextFromPdf(pdfDok)
        assert(pdfTekst!!.contains(forventetInnhold))
    }

    @Test
    fun `med kontaktInfo til arbeidsgiver`() {
        val tlf = "+4722555555"

        val medTelefon =
            im.copy(
                avsender =
                    im.avsender.copy(
                        tlf = tlf,
                    ),
            )
        writePDF(
            "med_begrunnelse",
            medTelefon,
        )
        val pdfTekst = extractTextFromPdf(PdfDokument(medTelefon).export())
        assert(pdfTekst!!.contains(tlf.formaterTelefonnummer()))
        assert(pdfTekst.contains(im.avsender.navn))
    }

    @Test
    fun `med begrunnelse`() {
        writePDF(
            "med_begrunnelse",
            im.copy(
                agp =
                    im.agp.shouldNotBeNull().copy(
                        redusertLoennIAgp =
                            RedusertLoennIAgp(
                                beloep = 0.0,
                                begrunnelse = RedusertLoennIAgp.Begrunnelse.FerieEllerAvspasering,
                            ),
                    ),
            ),
        )
    }

    @Test
    fun `med ingen arbeidsgiverperiode`() {
        val medAgp = im
        val agpErNull = im.copy(agp = null)
        val agpHarTomPeriodeListe = im.copy(agp = Arbeidsgiverperiode(emptyList(), null))
        val agpHarTomPeriodeListeMedBegrunnelse =
            im.copy(
                agp =
                    Arbeidsgiverperiode(
                        emptyList(),
                        RedusertLoennIAgp(
                            beloep = 0.0,
                            begrunnelse = RedusertLoennIAgp.Begrunnelse.FerieEllerAvspasering,
                        ),
                    ),
            )

        mapOf(
            "med_arbeidsgiverperiode" to medAgp,
            "med_arbeidsgiverperiode_lik_null" to agpErNull,
            "med_ingen_arbeidsgiver_perioder" to agpHarTomPeriodeListe,
            "med_ingen_arbeidsgiver_perioder_og_begrunnelse" to agpHarTomPeriodeListeMedBegrunnelse,
        ).forEach { (filNavn, im) ->
            writePDF(filNavn, im)
        }

        val pdfAgpRelevantTekst = "Betaler arbeidsgiver full lønn til arbeidstaker i arbeidsgiverperioden?"

        pdfTekstFraIm(medAgp) shouldContain pdfAgpRelevantTekst
        pdfTekstFraIm(agpErNull) shouldNotContain pdfAgpRelevantTekst
        pdfTekstFraIm(agpHarTomPeriodeListe) shouldNotContain pdfAgpRelevantTekst
        pdfTekstFraIm(agpHarTomPeriodeListeMedBegrunnelse) shouldNotContain pdfAgpRelevantTekst
        pdfTekstFraIm(agpHarTomPeriodeListeMedBegrunnelse) shouldContain "Ingen arbeidsgiverperiode"
        pdfTekstFraIm(agpHarTomPeriodeListeMedBegrunnelse) shouldContain RedusertLoennIAgp.Begrunnelse.FerieEllerAvspasering.tilTekst()
    }

    @Test
    fun `med inntekt endring årsak - alle varianter`() {
        val map = endringAarsakMap()

        map.forEach {
            writePDF(
                "med_inntekt_endring_${it.key}",
                im.copy(
                    inntekt =
                        im.inntekt.shouldNotBeNull().copy(
                            beloep = 123.0,
                            endringAarsaker = listOf(it.value),
                        ),
                ),
            )
        }
        writePDF(
            "med_ingen_aarsak_inntekt_endring",
            im.copy(
                inntekt =
                    im.inntekt.shouldNotBeNull().copy(
                        beloep = 123.0,
                        endringAarsaker = emptyList(),
                    ),
            ),
        )
    }

    @Test
    fun `mangler inntekt`() {
        val inntektsmeldingUtenInntekt =
            im.copy(
                inntekt = null,
            )

        writePDF(
            "uten_inntekt",
            inntektsmeldingUtenInntekt,
        )
        pdfTekstFraIm(inntektsmeldingUtenInntekt) shouldContain "Nav har ikke bedt om inntekt"
    }

    @Test
    fun `med en begrunnelse blir teksten lagt til`() {
        endringAarsaker.map { listOf(it) }.map { it.tilIm() }.forEach { im ->
            im.inntekt?.endringAarsaker?.forEach { endring ->
                pdfTekstFraIm(im) shouldContain "Endringsårsak${System.lineSeparator()}${endring.beskrivelse()}"
            }
        }
    }

    @Test
    fun `med 2, 3, 4, 5 eller 6 begrunnelser blir teksten lagt til`() {
        (2..6).forEach { n ->
            endringAarsaker
                .windowed(n, 1, partialWindows = false)
                .map { it.tilIm() }
                .forEach { im ->
                    im.inntekt?.endringAarsaker?.forEachIndexed { indeks, endring ->
                        val tekst = pdfTekstFraIm(im)
                        tekst shouldContain "Endringsårsak (${indeks + 1} av $n)"
                        tekst shouldContain endring.beskrivelse()
                    }
                }
        }
    }

    @Test
    fun `generert pdf tittel samsvarer med inntektsmelding type`() {
        val id = UUID.randomUUID()
        val avsenderSystem = AvsenderSystem(Orgnr.genererGyldig(), "TestSys", "1.0")

        listOf(
            Inntektsmelding.Type.Selvbestemt(id) to null,
            Inntektsmelding.Type.Fisker(id) to ", fisker med hyre",
            Inntektsmelding.Type.UtenArbeidsforhold(id) to ", unntatt registrering i Aa-registeret",
            Inntektsmelding.Type.Behandlingsdager(id) to ", behandlingsdager",
            Inntektsmelding.Type.Forespurt(id, true) to null,
            Inntektsmelding.Type.Forespurt(id, false) to ", arbeidsgiverperiode – ikke forespurt",
            Inntektsmelding.Type.ForespurtEkstern(id, true, avsenderSystem) to null,
            Inntektsmelding.Type.ForespurtEkstern(id, false, avsenderSystem) to ", arbeidsgiverperiode – ikke forespurt",
        ).forEach { (imType, forventetTillegg) ->
            val inntektsmelding = im.copy(type = imType)
            val pdfTekst = pdfTekstFraIm(inntektsmelding)

            val forventetTittel = "Inntektsmelding for sykepenger (endring${forventetTillegg.orEmpty()})"

            pdfTekst shouldContain forventetTittel
        }
    }

    @Test
    fun `med flere arbeidsforhold viser spørsmål og tabell`() {
        val flereArbeidsforhold = mockFlereArbeidsforhold()

        val imMedFlereArbeidsforhold =
            im.copy(
                type = Inntektsmelding.Type.Forespurt(UUID.randomUUID(), flereArbeidsforhold = flereArbeidsforhold),
            )

        val pdfTekst = pdfTekstFraIm(imMedFlereArbeidsforhold)
        writePDF("med_flere_arbeidsforhold", imMedFlereArbeidsforhold)

        pdfTekst shouldContain
            """
            Flere arbeidsforhold
            Har ansatt lik eller tilnærmet lik lønn i arbeidsforholdene (timelønn)?
            Nei
            Er personen sykmeldt fra alle arbeidsforhold?
            Nei
            Arbeidsforhold
            Inkludert i sykefravær Yrkesbeskrivelse Inntekt Stillingsprosent
            Ja Mekker 1 000,00 kr 30,00 %
            Nei Betjent 544,60 kr 60,00 %
            Sum: 1 544,60 kr 90,00 %
            """.trimIndent()
    }

    @Test
    fun `uten flere arbeidsforhold viser ikke seksjonen med Flere arbeidsforhold`() {
        val imUtenFlereArbeidsforhold = im.copy(type = Inntektsmelding.Type.Forespurt(UUID.randomUUID(), flereArbeidsforhold = null))
        val pdfTekst = pdfTekstFraIm(imUtenFlereArbeidsforhold)
        pdfTekst shouldNotContain "Flere arbeidsforhold"
    }

    @Test
    fun `forespurt viser Forespurt av Nav Ja uten årsak til manuell innsending`() {
        val avsenderSystem = AvsenderSystem(Orgnr.genererGyldig(), "TestSys", "1.0")

        listOf(
            Inntektsmelding.Type.Forespurt(UUID.randomUUID()),
            Inntektsmelding.Type.ForespurtEkstern(UUID.randomUUID(), true, avsenderSystem),
        ).forEach { imType ->
            val pdfTekst = pdfTekstFraIm(im.copy(type = imType))

            pdfTekst shouldContain "Forespurt av Nav${System.lineSeparator()}Ja"
            pdfTekst shouldNotContain "Årsak til manuell innsending"
        }
    }

    @Test
    fun `selvbestemt med situasjon viser Forespurt av Nav Nei og årsak til manuell innsending`() {
        val situasjon = SelvbestemtSituasjon.PapirSoeknad
        val imMedSituasjon = im.copy(type = Inntektsmelding.Type.Selvbestemt(UUID.randomUUID(), selvbestemtSituasjon = situasjon))

        val pdfTekst = pdfTekstFraIm(imMedSituasjon)
        writePDF("med_selvbestemt_situasjon", imMedSituasjon)

        pdfTekst shouldContain
            """
            Forespurt av Nav
            Nei
            Årsak til manuell innsending
            ${situasjon.tekst()}
            """.trimIndent()
    }

    @Test
    fun `selvbestemt uten situasjon viser Forespurt av Nav Nei uten årsak til manuell innsending`() {
        val imUtenSituasjon = im.copy(type = Inntektsmelding.Type.Selvbestemt(UUID.randomUUID()))
        val pdfTekst = pdfTekstFraIm(imUtenSituasjon)

        pdfTekst shouldContain "Forespurt av Nav${System.lineSeparator()}Nei"
        pdfTekst shouldNotContain "Årsak til manuell innsending"
    }

    private fun List<InntektEndringAarsak>.tilIm(): Inntektsmelding =
        im.copy(
            inntekt =
                im.inntekt.shouldNotBeNull().copy(
                    beloep = 123.0,
                    endringAarsaker = this,
                ),
        )

    private fun pdfTekstFraIm(im: Inntektsmelding): String {
        val pdfDok = PdfDokument(im).export()
        val pdfTekst = extractTextFromPdf(pdfDok)
        return pdfTekst.shouldNotBeNull()
    }

    private fun writePDF(
        title: String,
        im: Inntektsmelding,
    ) {
//      val file = File(System.getProperty("user.home"), "/Desktop/pdf/$title.pdf")
        val file = File.createTempFile(title, ".pdf")
        val writer = FileOutputStream(file)
        writer.write(PdfDokument(im).export())
        println("Lagde PDF $title med filnavn ${file.toPath()}")
    }

    // Hjelpemetode for å gjøre pdf til tekst for testing
    private fun extractTextFromPdf(pdf: ByteArray): String? {
        val pdfReader = PDDocument.load(pdf)
        val pdfStripper = PDFTextStripper()
        val allTextInDocument = pdfStripper.getText(pdfReader)
        pdfReader.close()
        return allTextInDocument
    }

    private fun endringAarsakMap(): HashMap<String, InntektEndringAarsak> {
        val perioder = listOf(Periode(dag, dag.plusDays(12)), Periode(dag.plusDays(13), dag.plusDays(18)))
        val map = HashMap<String, InntektEndringAarsak>()
        map["bonus"] = Bonus
        map["feilregistrert"] = Feilregistrert
        map["ferie"] = Ferie(perioder)
        map["ferietrekk"] = Ferietrekk
        map["nyansatt"] = Nyansatt
        map["nystilling"] = NyStilling(dag)
        map["nystillingsprosent"] = NyStillingsprosent(dag)
        map["permisjon"] = Permisjon(perioder)
        map["permittering"] = Permittering(perioder)
        map["sykefravaer"] = Sykefravaer(perioder)
        map["tariffendring"] = Tariffendring(dag, dag.plusDays(2))
        map["variglonnsendring"] = VarigLoennsendring(dag)
        return map
    }
}
