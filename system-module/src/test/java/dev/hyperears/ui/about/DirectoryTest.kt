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
        filterSupportBrands(query, filter = filter).flatMap { brand -> brand.entries.map { it.id } }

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
    fun publicCreditsPointToExistingEntriesAndDoNotAssignMaintainerByDefault() {
        val known = models.keys
        assertEquals("silverpoetry", contributions.single { it.pull == null }.login)
        assertEquals(contributions.size, contributions.distinctBy { Triple(it.githubId, it.pull, it.role) }.size)
        assertTrue(contributions.groupBy { it.login }.values.all { entries ->
            entries.distinctBy { it.githubId }.size == 1
        })
        for (person in contributions) {
            assertTrue(person.login.matches(Regex("[a-zA-Z0-9-]+")))
            assertTrue(person.description.isNotBlank())
            assertTrue(person.githubId > 0)
            assertEquals("https://avatars.githubusercontent.com/u/${person.githubId}?s=128&v=4", avatarUrl(person.githubId))
            if (person.pull != null) assertEquals("$PROJECT/pull/${person.pull}", person.pullUrl)
            assertTrue(known.containsAll(person.models))
            if (person.models.isNotEmpty()) assertNotNull(person.pull)
        }
        assertEquals(setOf("xibie111", "mimai114514"), contributions.filter {
            "rose-luli-x-gatt" in it.models
        }.map { it.login }.toSet())
    }

    @Test
    fun modelCreditsDistinguishOriginalAuthorsFromLaterChanges() {
        val fitclip = modelContributions("edifier-fitclip-ultra")
        assertEquals(listOf(33, 54), fitclip.map { it.pull })
        assertEquals(listOf(Credit.AUTHOR, Credit.GAME), fitclip.map { it.role })
        assertEquals("aodianjun", fitclip.map { it.login }.distinct().single())
        assertEquals(listOf(34, 100), modelContributions("moondrop-pudding").map { it.pull })
        assertEquals(listOf(39, 76), modelContributions("rose-luli-x-gatt").map { it.pull })
        assertEquals(Credit.AMBIENT, modelContributions("sony-wh-1000xm6").single().role)
        assertEquals(Credit.PROTOCOL, modelContributions("huawei-freebuds-4").single().role)
        assertTrue(modelContributions("vivo-tws-3e").isEmpty())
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
