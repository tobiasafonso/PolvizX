package com.example.stancetrees

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.example.stancetrees.data.auth.AuthErrorMapper
import com.example.stancetrees.data.model.TreeReference
import com.example.stancetrees.data.model.TreeSource
import com.example.stancetrees.domain.csv.CsvDatasetParser
import com.example.stancetrees.domain.tree.StanceColorMapper
import com.example.stancetrees.domain.tree.TimelineEvaluator
import com.example.stancetrees.domain.tree.TreeGraphAnalyzer
import com.example.stancetrees.domain.treemap.TreemapHierarchyBuilder
import com.example.stancetrees.domain.treemap.TreemapLayoutEngine
import com.example.stancetrees.shared.Node
import com.example.stancetrees.shared.TreeVisualData
import com.example.stancetrees.ui.theme.AppColors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

//------------------------------------------------------------------#
//                       FrontendDomainTest                         #
//----Responsabilidad:----------------------------------------------#
//    - Verificar los algoritmos puros de la capa de Logica y el    #
//      mapeo de colores, errores CSV y jerarquias sin depender UI  #
//------------------------------------------------------------------#

class FrontendDomainTest {

    private fun sampleTreeData(): TreeVisualData {
        // Arbol binario simple: raiz ID=100 (idx 0) -> hijos ID=10 (idx 1, Pro), ID=20 (idx 2, Anti)
        return TreeVisualData(
            count = 3,
            ids = listOf(100, 10, 20),
            x = listOf(0f, -100f, 100f),
            y = listOf(0f, 100f, 100f),
            c = listOf(0.5f, 0.9f, 0.1f),
            l = listOf(0, 1, 0, 2),
            timelineLabels = listOf("2025-01-01", "2025-02-01"),
            sizesOverTime = listOf(
                listOf(1.0f, 1.0f),
                listOf(1.0f, 1.0f),
                listOf(0.0f, 1.0f)
            ),
            colorsOverTime = listOf(
                listOf(0.5f, 0.5f),
                listOf(0.8f, 1.0f),
                listOf(0.1f, 0.2f)
            )
        )
    }

    @Test
    fun testTreeReferenceOwnerResolution() {
        val privateTree = TreeReference(userId = "uid_42", fileName = "debate.zip", source = TreeSource.PRIVATE)
        assertFalse(privateTree.isPublic)
        assertEquals("uid_42", privateTree.ownerId)

        val publicTree = TreeReference(userId = "uid_42", fileName = "debate.zip", source = TreeSource.PUBLIC)
        assertTrue(publicTree.isPublic)
        assertEquals("public", publicTree.ownerId)
    }

    @Test
    fun testComputeAncestorsTracesPathToRoot() {
        val data = sampleTreeData()
        val highlighted = TreeGraphAnalyzer.computeAncestors(setOf(20), data)
        assertEquals(setOf(20, 100), highlighted)
    }

    @Test
    fun testCalculateGlobalStanceUsesIndicesAndExcludesParent() {
        val data = sampleTreeData()
        val parentIndices = TreeGraphAnalyzer.buildParentIndices(data)
        val births = TimelineEvaluator.computeBirthProgress(data)

        // Sin timeline: solo hojas (10 Pro y 20 Anti) -> 50% Pro, 50% Anti, 2 topicos
        val staticEval = TimelineEvaluator(data, isTimelineActive = false, progress = 0f, parentIndices, births)
        val staticDist = TreeGraphAnalyzer.calculateGlobalStance(data, staticEval)
        assertEquals(2, staticDist.totalNodes)
        assertEquals(50, staticDist.proPct)
        assertEquals(50, staticDist.antiPct)
        assertEquals(0, staticDist.neuPct)

        // Con timeline en t=0.0: solo hoja 10 activa -> 100% Pro
        val t0Eval = TimelineEvaluator(data, isTimelineActive = true, progress = 0f, parentIndices, births)
        val t0Dist = TreeGraphAnalyzer.calculateGlobalStance(data, t0Eval)
        assertEquals(1, t0Dist.totalNodes)
        assertEquals(100, t0Dist.proPct)
    }

    @Test
    fun testParseStanceBreakdown() {
        val mixed = TreeGraphAnalyzer.parseStanceBreakdown("62% Pro, 32% Anti, 6% Neutral")
        assertEquals(62, mixed.proPct)
        assertEquals(32, mixed.antiPct)
        assertEquals(6, mixed.neuPct)

        val unanimous = TreeGraphAnalyzer.parseStanceBreakdown("Unanimous Anti")
        assertEquals(0, unanimous.proPct)
        assertEquals(100, unanimous.antiPct)
    }

    @Test
    fun testHierarchyLevelsAndInOrderTraversal() {
        val n1 = Node(id = 1, child_left = 2, child_right = 3)
        val n2 = Node(id = 2)
        val n3 = Node(id = 3)
        val map = listOf(n1, n2, n3).associateBy { it.id }

        val levels = TreeGraphAnalyzer.calculateHierarchyLevels(1, map)
        assertEquals(0, levels[1])
        assertEquals(1, levels[2])
        assertEquals(1, levels[3])

        val order = mutableListOf<Int>()
        TreeGraphAnalyzer.collectInOrder(1, map, order)
        assertEquals(listOf(2, 1, 3), order)
    }

    @Test
    fun testTimelineEvaluatorPositionAndBranchStats() {
        val data = sampleTreeData()
        val parentIndices = TreeGraphAnalyzer.buildParentIndices(data)
        val idToIndex = TreeGraphAnalyzer.buildIdToIndexMap(data)
        val births = TimelineEvaluator.computeBirthProgress(data)

        val eval = TimelineEvaluator(data, isTimelineActive = true, progress = 1.0f, parentIndices, births)
        assertEquals(1.0f, eval.stanceValue(1))
        val posNode20Start = eval.animatedPosition(2)
        assertEquals(Offset(0f, 0f), posNode20Start)

        val stats = eval.computeDynamicBranchStats(mapOf(10 to setOf(10)), idToIndex, 3)
        val branch10 = stats[10]
        assertNotNull(branch10)
        assertEquals(1, branch10.activeCount)
    }

    @Test
    fun testCsvParserWithQuotesAndColumnDetection() {
        val csv = """
            tweet_id,full_text,stance_label,lat,lon
            123,"Hello, ""world""!",2.0,-38.7,-62.2
            456,"Not convinced at all",anti,-34.6,-58.4
            789,"Just sharing news",1.0,,
        """.trimIndent().encodeToByteArray()

        val config = CsvDatasetParser.parseHeadersAndSamples("climate_tweets.csv", csv)
        assertEquals(listOf("tweet_id", "full_text", "stance_label", "lat", "lon"), config.headers)
        val expectedTexts = listOf("Hello, \"world\"!", "Not convinced at all", "Just sharing news")
        assertEquals(expectedTexts, config.colSamples["full_text"])

        val detected = CsvDatasetParser.detectDefaultColumns(config)
        assertEquals("full_text", detected.textColumn)
        assertEquals("stance_label", detected.stanceColumn)
        assertEquals("lat", detected.latitudeColumn)
        assertEquals("lon", detected.longitudeColumn)
        assertEquals("tweet_id", detected.tweetIdColumn)
        assertTrue(detected.isTwitterDataset)
        assertEquals("Pro", detected.inferredStances["2.0"])
        assertEquals("Anti", detected.inferredStances["anti"])
        assertEquals("Neutral", detected.inferredStances["1.0"])
    }

    @Test
    fun testTreemapBuilderAndLayoutHitTesting() {
        val data = sampleTreeData()
        val rootNode = TreemapHierarchyBuilder(data).build()
        assertEquals(2, rootNode.weight)

        val layout = TreemapLayoutEngine.computeLayout(rootNode, Rect(0f, 0f, 1f, 1f))
        assertEquals(1, layout.children.size)

        val clickedLeaf = TreemapLayoutEngine.findClicked(layout, Offset(10f, 10f), 200f, 100f)
        assertNotNull(clickedLeaf)
        assertEquals(10, clickedLeaf.node.id)

        val outside = TreemapLayoutEngine.findClicked(layout, Offset(500f, 500f), 200f, 100f)
        assertNull(outside)
    }

    @Test
    fun testStanceColorMappers() {
        assertEquals(AppColors.StancePro, StanceColorMapper.colorForNumericStance(2.0))
        assertEquals(AppColors.StanceNeutral, StanceColorMapper.colorForNumericStance(1.0))
        assertEquals(AppColors.StanceAnti, StanceColorMapper.colorForNumericStance(0.0))
        assertEquals(AppColors.StanceNeutral, StanceColorMapper.colorForNumericStance(null))

        val proColor = StanceColorMapper.colorForStance(1.0f)
        assertEquals(1f, proColor.green)
        assertEquals(0f, proColor.red)
    }

    @Test
    fun testAuthErrorMapperTranslatesKnownTokens() {
        val expectedNotFound = "No account found with that email."
        assertEquals(expectedNotFound, AuthErrorMapper.toFriendlyMessage("EMAIL_NOT_FOUND"))
        assertEquals(expectedNotFound, AuthErrorMapper.toFriendlyMessage("Firebase: auth/user-not-found"))
        assertEquals("Incorrect email or password.", AuthErrorMapper.toFriendlyMessage("INVALID_LOGIN_CREDENTIALS"))
    }
}
