package dev.hyperears.ui.about

import dev.hyperears.integration.HeadsetShape
import dev.hyperears.localization.ChineseLabels
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class DirectoryTest {
    @get:Rule val labels = ChineseLabels()

    private val models get() = supportBrands.flatMap(SupportBrand::entries).associateBy { it.id }

    private fun ids(query: String, filter: DeviceFilter) =
        CatalogFilter(type = filter).applyTo(filterSupportBrands(query)).flatMap { brand -> brand.entries.map { it.id } }

    @Test
    fun silhouetteAndTelemetryLayoutAreIndependent() {
        assertEquals(HeadsetShape.NECKBAND, models.getValue("theastro-openpro-s2").shape)
        assertTrue("theastro-openpro-s2" in ids("", DeviceFilter.NECKBAND))
        assertFalse("theastro-openpro-s2" in ids("", DeviceFilter.WIRELESS))
        assertEquals(HeadsetShape.BUD, models.getValue("technics-eah-az80").shape)
        assertNull(models.getValue("bose-headphones-family").shape)
        assertFalse("bose-headphones-family" in ids("", DeviceFilter.HEADPHONES))
        assertTrue("huawei-freeclip-2" in ids("耳夹", DeviceFilter.CLIP))
        assertEquals(HeadsetShape.OPEN_STEM, models.getValue("vivo-tws-air3-pro").shape)
    }

    @Test
    fun queryCombinesModelAliasTypeAndTranslatedControlLabels() {
        assertEquals(listOf("sony-wh-1000xm4"), ids("xm4", DeviceFilter.HEADPHONES))
        assertEquals(listOf("sony-wf-1000xm4"), ids("XM4", DeviceFilter.WIRELESS))
        assertEquals(listOf("sony-wh-1000xm4"), ids("Sony 头戴式 XM4 wind", DeviceFilter.ALL))
        assertTrue(ids("HT20", DeviceFilter.NECKBAND).isEmpty())
        assertEquals(listOf("qcy-melobuds-n20"), ids("HT20", DeviceFilter.WIRELESS))
        assertEquals("游戏模式", models.getValue("edifier-fitclip-ultra").modes)
        assertFalse(models.getValue("huawei-freeclip-2").hasControls)
    }

    @Test
    fun publicCreditsPointToExistingEntriesAndOriginalEvidence() {
        val known = models.keys
        assertEquals("silverpoetry", contributions.single { it.role == Credit.PROJECT }.login)
        assertEquals(contributions.size, contributions.distinctBy { Triple(it.githubId, it.source, it.role) }.size)
        assertTrue(contributions.groupBy { it.login }.values.all { entries ->
            entries.distinctBy { it.githubId }.size == 1
        })
        for (person in contributions) {
            assertTrue(person.login.matches(Regex("[a-zA-Z0-9-]+")))
            assertTrue(person.description.isNotBlank())
            assertTrue(person.githubId > 0)
            assertEquals("https://avatars.githubusercontent.com/u/${person.githubId}?s=128&v=4", avatarUrl(person.githubId))
            if (person.models.isNotEmpty()) assertTrue(person.sourceUrl.startsWith("$PROJECT/"))
            assertEquals(person.role == Credit.PROJECT, person.source == "-")
        }
        for (id in known) {
            val credits = modelContributions(id)
            assertTrue(id, credits.first().role.primary)
            assertEquals(id, credits.size, credits.distinctBy { it.source }.size)
            assertFalse(id, credits.any { it.role == Credit.PROJECT })
        }
    }

    @Test
    fun modelCreditsDistinguishOriginalAuthorsFromLaterChanges() {
        val fitclip = modelContributions("edifier-fitclip-ultra")
        assertEquals(listOf("pull/33", "pull/54", "pull/61"), fitclip.take(3).map { it.source })
        assertEquals(listOf(Credit.AUTHOR, Credit.GAME, Credit.SINGLE_BATTERY), fitclip.take(3).map { it.role })
        assertEquals("aodianjun", fitclip.map { it.login }.distinct().single())
        assertEquals(listOf("pull/34", "pull/100"), modelContributions("moondrop-pudding").take(2).map { it.source })
        val rose = modelContributions("rose-luli-x-gatt")
        assertEquals(listOf("pull/39", "pull/76"), rose.take(2).map { it.source })
        assertEquals(Credit.REPORT, rose.last().role)
        val wh = modelContributions("sony-wh-1000xm6")
        assertEquals(listOf(Credit.IMPLEMENTATION, Credit.AMBIENT), wh.map { it.role })
        assertEquals("sammary114", modelContributions("huawei-freebuds-4").first().login)
        assertEquals(Credit.AUTHOR, modelContributions("huawei-freebuds-4").first().role)
        assertEquals(Credit.AUTHOR, modelContributions("sony-wf-1000xm6").first().role)
    }

    @Test
    fun eachModelShowsOneRowPerPersonWithEverySourceStillReachable() {
        val t3 = modelContributions("dailing-t3").byContributor().single()
        assertEquals("Jgckm", t3.first().login)
        assertEquals(listOf("pull/129", "pull/132"), t3.map { it.source })
        assertEquals(listOf(Credit.AUTHOR, Credit.HANDSHAKE), t3.map { it.role })

        val mo3 = modelContributions("swarmoo-mo3-pro").byContributor()
        assertEquals(listOf("silverpoetry", "ZaneZhang111"), mo3.map { it.first().login })
        assertEquals(listOf("Issue #97"), mo3.last().map { it.reference }.distinct())
        assertEquals(3, mo3.last().map { it.sourceUrl }.distinct().size)

        for (id in models.keys) {
            for (records in modelContributions(id).groupBy { it.role.report }.values) {
                val people = records.byContributor()
                assertEquals(id, records.map { it.githubId }.distinct(), people.map { it.first().githubId })
                for (person in people) {
                    assertEquals(id, records.filter { it.githubId == person.first().githubId }, person)
                }
            }
        }
    }

    @Test
    fun issuesCanDocumentProtocolEvidenceAndTestingWithoutAssigningCodeAuthorship() {
        val onePlus = modelContributions("oneplus-buds-4")
        assertEquals(Credit.IMPLEMENTATION, onePlus.first().role)
        assertTrue(onePlus.first().sourceUrl.startsWith("$PROJECT/commit/a28e8b2"))
        val tester = onePlus.single { it.role == Credit.VERIFICATION }
        assertEquals("zyanvan", tester.login)
        assertEquals("Issue #94", tester.reference)
        assertEquals("$PROJECT/issues/94#issuecomment-6558665113", tester.sourceUrl)
        val robin = modelContributions("moondrop-robin").single { it.role == Credit.CAPTURE }
        assertEquals("Star-ZER0", robin.login)
        assertEquals("$PROJECT/issues/28", robin.sourceUrl)
        val mo3 = modelContributions("swarmoo-mo3-pro").filter { it.login == "ZaneZhang111" }
        assertEquals(listOf(Credit.CAPTURE, Credit.VERIFICATION, Credit.SINGLE_CHECK), mo3.map { it.role })
        assertEquals(3, mo3.distinctBy { it.source }.size)
        assertTrue(modelContributions("edifier-headphones-family").single { it.reference == "Issue #156" }.role.report)
        assertEquals(Credit.REFERENCE, modelContributions("qcy-crossky-c50s").single { it.source == "pull/21" }.role)
    }

    @Test
    fun publicAndReferenceProfilesHaveExplicitSources() {
        val entries = models
        val required = entries.values.filter {
            it.evidence in setOf(EvidenceLevel.PUBLIC_IMPLEMENTATION, EvidenceLevel.REFERENCE_PROTOCOL)
        }
        for (source in protocolSources) {
            assertTrue(source.url.startsWith("https://"))
            assertTrue(entries.keys.containsAll(source.models))
        }
        for (entry in required) assertTrue(entry.id, protocolSources.any { entry.id in it.models })
        assertEquals("ScrewVivoTWS", protocolSources.single { "vivo-tws-3e" in it.models }.name)
        assertTrue(protocolSources.none { "standard-bluetooth-headset" in it.models })
    }

    @Test
    fun referencePurposeDependsOnTheModelAndTheMaterialUsed() {
        fun purpose(name: String, id: String) = protocolSources.single { it.name == name && id in it.models }.purpose
        assertEquals(dev.hyperears.R.string.source_check, purpose("OpenFreebuds", "huawei-freebuds-5i"))
        assertEquals(dev.hyperears.R.string.source_protocol, purpose("OpenFreebuds", "huawei-freebuds-pro3"))
        assertEquals(dev.hyperears.R.string.source_behavior, purpose("HyperOriG", "nicehck-yuandao-orig-in"))
        assertEquals(dev.hyperears.R.string.source_protocol, purpose("OppoPods · 1812z", "oppo-enco-air2-pro"))
    }

    @Test
    fun protocolAndIndependentReportsAreNotDuplicated() {
        val model = models.getValue("qcy-melobuds-n20")
        assertTrue(model.document.endsWith(".md"))
        val report = "$PROJECT/pull/171#issuecomment-1"
        val rows = sequenceOf(
            "id\tsource",
            "other\t$PROJECT/issues/33",
            "${model.id}\t${model.document}",
            "${model.id}\t$report",
            "${model.id}\t$report",
            "${model.id}\thttps://example.com/not-a-report",
        )
        assertEquals(listOf(report), testLinks(rows, model))
        assertTrue(documentUrl(model.document).startsWith("$PROJECT/blob/main/docs/"))
    }
}
