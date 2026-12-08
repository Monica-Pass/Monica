package takagi.ru.monica.autofill_ng.fixture

import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import java.io.Closeable
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/** Loopback-only payment form. Reports equality flags, never the field contents. */
internal class ChromePaymentFixture : Closeable {
    val filledMask = AtomicInteger(0)
    val submissions = AtomicInteger(0)
    // Layout measurements only: instrumentation injects the actual touch. The page
    // never sets a field value or invokes an autofill API.
    data class FieldPoint(val x: Float, val yFromBottom: Float, val viewportWidth: Float)
    val cardPoint = AtomicReference<FieldPoint?>(null)
    val expiryPoint = AtomicReference<FieldPoint?>(null)
    private val server = MockWebServer().apply {
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.requestUrl?.encodedPath
                if (path == "/result") {
                    request.requestUrl?.queryParameter("mask")?.toIntOrNull()?.let(filledMask::set)
                    val query = requireNotNull(request.requestUrl)
                    fun point(prefix: String): FieldPoint? {
                        val x = query.queryParameter(prefix + "x")?.toFloatOrNull() ?: return null
                        val y = query.queryParameter(prefix + "y")?.toFloatOrNull() ?: return null
                        val width = query.queryParameter("width")?.toFloatOrNull() ?: return null
                        return FieldPoint(x, y, width)
                    }
                    point("card")?.let(cardPoint::set)
                    point("expiry")?.let(expiryPoint::set)
                    return MockResponse().setResponseCode(204)
                }
                if (path == "/submit") submissions.incrementAndGet()
                return MockResponse().setHeader("Content-Type", "text/html; charset=utf-8")
                    .setBody("""
                        <meta name="viewport" content="width=device-width,initial-scale=1">
                        <title>Monica synthetic checkout</title>
                        <style>body{font:16px sans-serif;padding:10px}label{display:block;margin:8px 0}input{display:block;font:18px sans-serif;width:90%;padding:5px}</style>
                        <h3>Synthetic checkout — no payment</h3>
                        <form action="/submit">
                        <label>Card number<input id="card-number" autocomplete="cc-number" inputmode="numeric"></label>
                        <label>Expiry<input id="card-expiry" autocomplete="cc-exp" placeholder="MM/YY"></label>
                        <label>Security code<input id="card-code" autocomplete="cc-csc" inputmode="numeric"></label>
                        <label>Cardholder<input id="card-holder" autocomplete="cc-name"></label>
                        </form><p id="result">No fields filled</p>
                        <script>
                        function report(){
                          const value=id=>document.getElementById(id).value;
                          const flags=[value('card-number').replace(/\s/g,'')==='4242424242424242',
                            ['08/30','08/2030','0830'].includes(value('card-expiry').replace(/\s/g,'')),
                            value('card-code')==='123',value('card-holder')==='Test Person'];
                          const mask=flags.reduce((n,ok,i)=>n+(ok?(1<<i):0),0);
                          document.getElementById('result').textContent='Filled flags: '+mask;
                          const point=id=>{const r=document.getElementById(id).getBoundingClientRect();
                            return [r.x+r.width/2,innerHeight-r.y-r.height/2].map(v=>v*devicePixelRatio)};
                          const card=point('card-number'),expiry=point('card-expiry');
                          fetch('/result?mask='+mask+'&cardx='+card[0]+'&cardy='+card[1]+
                            '&expiryx='+expiry[0]+'&expiryy='+expiry[1]+'&width='+innerWidth*devicePixelRatio);
                        }
                        document.addEventListener('input',report);document.addEventListener('change',report);
                        setInterval(report,250);
                        </script>
                    """.trimIndent())
            }
        }
        start(java.net.InetAddress.getByName("127.0.0.1"), 0)
    }
    val url: String get() = server.url("/checkout").newBuilder().host("127.0.0.1").build().toString()
    override fun close() = server.shutdown()
}
