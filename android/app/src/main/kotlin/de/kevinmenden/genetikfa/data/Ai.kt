package de.kevinmenden.genetikfa.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import de.kevinmenden.genetikfa.core.GenetikJson
import de.kevinmenden.genetikfa.core.Knowledge
import de.kevinmenden.genetikfa.core.cases.CaseGenerator
import de.kevinmenden.genetikfa.core.cases.CaseIndex
import de.kevinmenden.genetikfa.core.cases.CaseSpec
import de.kevinmenden.genetikfa.core.cards.StarterCards
import de.kevinmenden.genetikfa.core.cards.StarterCatalogue
import de.kevinmenden.genetikfa.core.research.WebResearch
import de.kevinmenden.genetikfa.core.research.WebResearcher
import de.kevinmenden.genetikfa.core.visuals.SpendingLedger
import de.kevinmenden.genetikfa.core.visuals.VisualGeneration
import de.kevinmenden.genetikfa.core.visuals.VisualGenerator
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.time.Instant
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * OpenRouter-Schlüssel, verschlüsselt mit einem Schlüssel aus dem Android Keystore (verlässt das Gerät nie).
 * Liegt in der eigenen Datei „secure“, die von Cloud-Backup und Geräteumzug ausgenommen ist.
 */
class SecretStore(context: Context) {
    private val prefs = context.getSharedPreferences("secure", Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build())
        return gen.generateKey()
    }

    var apiKey: String?
        get() {
            val stored = prefs.getString(FIELD, null) ?: return null
            return runCatching {
                val bytes = Base64.decode(stored, Base64.NO_WRAP)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_LENGTH))
                String(cipher.doFinal(bytes, IV_LENGTH, bytes.size - IV_LENGTH), Charsets.UTF_8)
            }.getOrNull()?.takeIf { it.isNotBlank() }
        }
        set(value) {
            val v = value?.trim().orEmpty()
            if (v.isEmpty()) { prefs.edit().remove(FIELD).apply(); return }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key())
            val out = cipher.iv + cipher.doFinal(v.toByteArray(Charsets.UTF_8))
            prefs.edit().putString(FIELD, Base64.encodeToString(out, Base64.NO_WRAP)).apply()
        }

    private companion object {
        const val ALIAS = "genetikfa-openrouter"
        const val FIELD = "openrouterKey"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH = 12
    }
}

/** Modell, Monatslimit und Kostenzähler (ohne Schlüssel; der liegt im [SecretStore]) */
class AiSettings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var model: String
        get() = prefs.getString("aiModel", null)?.trim()?.takeIf { it.isNotEmpty() } ?: DEFAULT_MODEL
        set(v) = prefs.edit().putString("aiModel", v.trim()).apply()

    var monthlyLimit: Double
        get() = prefs.getFloat("aiMonthlyLimit", 0f).toDouble().takeIf { it > 0 } ?: DEFAULT_LIMIT
        set(v) = prefs.edit().putFloat("aiMonthlyLimit", v.toFloat()).apply()

    /** Referenzwissen (Themennotiz, Orphanet) mitschicken */
    var useKnowledge: Boolean
        get() = prefs.getBoolean("aiUseKnowledge", true)
        set(v) = prefs.edit().putBoolean("aiUseKnowledge", v).apply()

    /** KI im Falltraining: neue Fälle und Rückmeldung zu freien Antworten */
    var caseAi: Boolean
        get() = prefs.getBoolean("aiCases", true)
        set(v) = prefs.edit().putBoolean("aiCases", v).apply()

    /** „Tiefer gehen“: Websuche auf vertrauenswürdigen Seiten */
    var webSearch: Boolean
        get() = prefs.getBoolean("aiWebSearch", true)
        set(v) = prefs.edit().putBoolean("aiWebSearch", v).apply()

    var ledger: SpendingLedger
        get() = (prefs.getString("aiLedger", null)?.let { runCatching { GenetikJson.decodeFromString(SpendingLedger.serializer(), it) }.getOrNull() }
            ?: SpendingLedger()).current(Instant.now())
        set(v) = prefs.edit().putString("aiLedger", GenetikJson.encodeToString(SpendingLedger.serializer(), v)).apply()

    companion object {
        const val DEFAULT_MODEL = "mistralai/mistral-5-flash"
        const val DEFAULT_LIMIT = 5.0
        /** Vorschläge; jedes OpenRouter-Modell mit strukturierter Ausgabe geht auch */
        val suggestedModels = listOf("mistralai/mistral-5-flash", "anthropic/claude-haiku-5.5", "anthropic/claude-sonnet-5")

        fun formatUsd(v: Double): String = String.format(Locale.GERMANY, if (v < 1) "%.3f $" else "%.2f $", v)
    }
}

/** Referenzwissen aus den Assets (Ordner Knowledge/ im Repo), einmal geladen */
class KnowledgeBase(private val context: Context) {
    private fun read(path: String): String? = runCatching { context.assets.open(path).bufferedReader().use { it.readText() } }.getOrNull()
    val knowledge: Knowledge by lazy { Knowledge.load(::read) }
    /** Eingebaute Fälle (Knowledge/cases) */
    val cases: List<CaseSpec> by lazy { CaseIndex.loadAll(::read) }
    /** Fertige Karteikarten je Thema (Knowledge/cards) */
    val starterCards: StarterCatalogue by lazy { StarterCards.load(knowledge.topics.topics.map { it.id }, ::read) }
    /** Erlaubte Seiten für „Tiefer gehen“ (Knowledge/trusted-sites.json) */
    val trustedSites: WebResearch.TrustedSites by lazy {
        read("trusted-sites.json")?.let { runCatching { WebResearch.TrustedSites.decode(it) }.getOrNull() } ?: WebResearch.TrustedSites()
    }
    val orphanetAttribution: String? get() = knowledge.diseases.license?.attribution
    val diseaseCount: Int get() = knowledge.diseases.diseases.size
    val topicCount: Int get() = knowledge.topics.topics.size
}

/** Fragt OpenRouter nach einer Visualisierung. Gesendet werden nur Thema und Referenzwissen, nie Buchtext. */
class AiService(private val secrets: SecretStore, private val settings: AiSettings, private val knowledge: KnowledgeBase) {
    /** Blockierend, auf Dispatchers.IO aufrufen */
    fun generate(topic: String, kind: VisualGeneration.Kind): VisualGenerator.Result {
        VisualGeneration.checkTopic(topic)
        val key = secrets.apiKey ?: throw VisualGeneration.GenerationException.NoKey()
        if (settings.ledger.total >= settings.monthlyLimit) throw VisualGeneration.GenerationException.BudgetExceeded()
        val context = if (settings.useKnowledge) knowledge.knowledge.buildContext(topic) else null
        val generator = VisualGenerator(
            send = { body -> post(key, body) },
            onReply = { settings.ledger = settings.ledger.adding(it.cost, Instant.now()) },
        )
        return generator.generate(topic, kind, settings.model, context)
    }

    private fun caseGenerator(): CaseGenerator {
        val key = secrets.apiKey ?: throw VisualGeneration.GenerationException.NoKey()
        if (settings.ledger.total >= settings.monthlyLimit) throw VisualGeneration.GenerationException.BudgetExceeded()
        return CaseGenerator(send = { body -> post(key, body) },
            onReply = { settings.ledger = settings.ledger.adding(it.cost, Instant.now()) })
    }

    /** Neuer KI-Fall; nur geprüfte Fälle kommen zurück. Blockierend, auf Dispatchers.IO aufrufen. */
    fun generateCase(topic: String): CaseGenerator.Result {
        VisualGeneration.checkTopic(topic)
        return caseGenerator().generate(topic, settings.model, knowledge.knowledge, useContext = settings.useKnowledge)
    }

    /** Kurze Rückmeldung zu einer freien Antwort. Gesendet werden Fall, Frage, erwartete Punkte und ihre Antwort. */
    fun caseFeedback(case: CaseSpec, index: Int, answer: String): String =
        caseGenerator().feedback(case, index, answer, settings.model, if (settings.useKnowledge) knowledge.knowledge else null).content.trim()

    /**
     * „Tiefer gehen“: Websuche nur auf den erlaubten Seiten. Gesendet werden Thema, ihre Frage und (falls eingeschaltet)
     * das Referenzwissen, nie Buchtext. Blockierend, auf Dispatchers.IO aufrufen.
     */
    fun research(topic: String, own: String?): WebResearcher.Result {
        val question = WebResearch.question(topic, own)
        val key = secrets.apiKey ?: throw VisualGeneration.GenerationException.NoKey()
        if (settings.ledger.total >= settings.monthlyLimit) throw VisualGeneration.GenerationException.BudgetExceeded()
        val sites = knowledge.trustedSites
        check(sites.sites.isNotEmpty()) { "Die Liste der erlaubten Seiten fehlt." }
        val context = if (settings.useKnowledge) knowledge.knowledge.buildContext(question) else null
        return WebResearcher(
            send = { body -> post(key, body, WebResearch.ENDPOINT, WebResearch::parseReply) },
            onCost = { settings.ledger = settings.ledger.adding(it, Instant.now()) },
        ).research(question, settings.model, sites, context)
    }

    private fun post(key: String, body: String): VisualGeneration.Reply =
        post(key, body, VisualGeneration.ENDPOINT, VisualGeneration::parseReply)

    private fun <T> post(key: String, body: String, endpoint: String, parse: (Int, String) -> T): T {
        val c = URL(endpoint).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 20_000
            c.readTimeout = 120_000
            c.doOutput = true
            VisualGeneration.headers(key).forEach { (k, v) -> c.setRequestProperty(k, v) }
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = c.responseCode
            val text = (if (status in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            return parse(status, text)
        } finally {
            c.disconnect()
        }
    }
}
