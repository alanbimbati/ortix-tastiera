package it.ortix.tastiera

import android.util.Log
import android.util.Xml
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import java.io.File
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.kxml2.io.KXmlParser
import tribixbite.cleverkeys.KeyValue
import tribixbite.cleverkeys.KeyboardData

/** I simboli di Ortix Tastiera stanno dove li descrive docs/simboli.md. */
class SimboliTest {
    @Before
    fun setup() {
        mockkStatic(Log::class)
        every { Log.d(any(), any<String>()) } returns 0
        every { Log.w(any(), any<String>()) } returns 0
        every { Log.e(any(), any<String>()) } returns 0
        every { Log.e(any(), any<String>(), any()) } returns 0
        mockkStatic(Xml::class)
        every { Xml.newPullParser() } answers { KXmlParser() }
    }

    @After
    fun tearDown() = unmockkAll()

    private fun load(name: String) = KeyboardData.load_string_exn(File("src/main/layouts/$name.xml").readText())

    private fun KeyboardData.Row.text(): String =
        keys.joinToString(" ") { it.keys[0]!!.let { k -> if (k.getKind() == KeyValue.Kind.Keyevent) "⌫" else k.getString() } }

    @Test
    fun letterehannoISimboliDiGboard() {
        val rows = load("latn_qwerty_it").rows
        fun hints(r: Int) = rows[r].keys.mapNotNull { it.hint?.getString() }.joinToString(" ")
        assertThat(hints(0)).isEqualTo("1 2 3 4 5 6 7 8 9 0")
        assertThat(hints(1)).isEqualTo("@ # € _ & - + ( )")
        assertThat(hints(2)).isEqualTo("* \" ' : ; ! ?")
    }

    @Test
    fun primaPagina() {
        val rows = load("symbols_ortix_1").rows
        assertThat(rows[0].text()).isEqualTo("1 2 3 4 5 6 7 8 9 0")
        assertThat(rows[1].text()).isEqualTo("@ # € _ & - + ( ) /")
        assertThat(rows[2].keys.drop(1).dropLast(1).joinToString(" ") { it.keys[0]!!.getString() })
            .isEqualTo("* \" ' : ; ! ?")
        assertThat(rows[2].keys.first().keys[0]!!.getString()).isEqualTo("=\\<")
    }

    @Test
    fun secondaPaginaEVarianti() {
        val rows = load("symbols_ortix_2").rows
        assertThat(rows[0].text()).isEqualTo("~ ` | • √ π ÷ × § ∆")
        assertThat(rows[1].text()).isEqualTo("£ ¢ $ ¥ ^ ° = { } \\")
        val all = (load("symbols_ortix_1").rows + rows).flatMap { it.keys }
        for (key in all.filter { it.hint != null }) {
            assertWithMessage("la variante senza muoversi scrive il tasto")
                .that(key.hint).isEqualTo(key.keys[0])
        }
        val quote = all.first { it.keys[0]?.getString() == "\"" && it.hint != null }
        assertThat(quote.keys.mapNotNull { it?.getString() }).containsAtLeast("«", "»")
    }
}
