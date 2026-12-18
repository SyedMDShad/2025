package bd.shad.islam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParseTest {
    private val mb = FSources.byId("mb")!!
    private val ak = FSources.byId("ak")!!

    @Test fun bingRss() {
        val xml = """<?xml version="1.0" encoding="utf-8" ?><rss version="2.0"><channel><title>Bing</title>
            <item><title>নামাযে সূরা ভুলে গেলে করণীয় - Muslim Bangla</title><link>https://muslimbangla.com/masail/12345/নামাযে-সূরা</link>
            <description>প্রশ্ন: নামাযে সূরা ...</description></item>
            <item><title>Muslim Bangla home</title><link>https://muslimbangla.com/</link><description>x</description></item>
            <item><title>Other</title><link>https://example.com/masail/1</link><description>x</description></item>
            </channel></rss>"""
        val hits = Parse.forSource(Parse.bingRss(xml), mb)
        assertEquals(1, hits.size)
        assertEquals("নামাযে সূরা ভুলে গেলে করণীয়", hits[0].title)
        assertTrue(hits[0].snippet.startsWith("প্রশ্ন"))
    }

    @Test fun ddg() {
        val html = """<div class="result results_links"><h2><a class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fwww.alkawsar.com%2Fbn%2Farticle%2F3646%2F&rut=abc">আনওয়ারুল কুরআন : প্রশ্নোত্তর</a></h2>
            <a class="result__snippet">কুরআন বিষয়ক প্রশ্ন</a></div>
            <div class="result"><a class="result__a" href="https://duckduckgo.com/y.js?ad=1">ad</a></div>"""
        val hits = Parse.forSource(Parse.ddgHtml(html), ak)
        assertEquals(1, hits.size)
        assertEquals("https://www.alkawsar.com/bn/article/3646/", hits[0].url)
        assertEquals("কুরআন বিষয়ক প্রশ্ন", hits[0].snippet)
    }

    @Test fun bingCk() {
        val target = "https://muslimbangla.com/masail/99/x"
        val b64 = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(target.toByteArray())
        assertEquals(target, Parse.bingTarget("https://www.bing.com/ck/a?!&&p=abc&u=a1$b64&ntb=1"))
        val html = """<ol><li class="b_algo"><h2><a href="https://www.bing.com/ck/a?!&&p=abc&u=a1$b64&ntb=1">যাকাত - মুসলিম বাংলা</a></h2><div class="b_caption"><p>snippet</p></div></li></ol>"""
        val hits = Parse.forSource(Parse.bingHtml(html), mb)
        assertEquals(1, hits.size); assertEquals("যাকাত", hits[0].title)
    }

    @Test fun keys() {
        assertEquals(Parse.answerKey("https://www.muslimbangla.com/masail/55/a-b"), Parse.answerKey("https://muslimbangla.com/masail/55/other"))
        assertTrue(mb.owns("https://m.muslimbangla.com/masail/1/x"))
        assertFalse(mb.owns("https://muslimbangla.com/article/1"))
    }

    @Test fun list() {
        val html = """<html><body><nav><a href="/masails">সব</a></nav>
            <div class="card"><a href="/masail/120731/শারদীয়-শুভেচ্ছা">শারদীয় শুভেচ্ছা জানানোর বিধান</a></div>
            <div class="card"><a href="/masail/10882/প্রসাদ">হিন্দুদের প্রসাদ খাওয়া</a><a href="/masail/10882/প্রসাদ">হিন্দুদের প্রসাদ খাওয়া</a></div>
            </body></html>"""
        val hits = Parse.muslimBanglaList(html)
        assertEquals(2, hits.size)
        assertTrue(hits[0].url.startsWith("https://muslimbangla.com/masail/120731/"))
    }

    @Test fun article() {
        val html = """<html><head><title>মসজিদে মোবাইল ব্যবহার | Muslim Bangla</title></head><body>
            <header><a href="/">Home</a><a href="/masails">মাসায়েল</a></header>
            <div class="sidebar"><a href="/x">অন্য মাসআলা ১</a><a href="/y">অন্য মাসআলা ২</a></div>
            <div class="wrap"><h1>মসজিদে মোবাইল ব্যবহার</h1>
              <div class="body"><p>প্রশ্ন:</p><p>মসজিদে মোবাইল ফোন ব্যবহার করা কি জায়েয? অনেকে নামাযের সময় ফোন বন্ধ করেন না।</p>
              <p>উত্তর:</p><p>মসজিদ আল্লাহর ঘর। সেখানে দুনিয়াবি কথা ও কাজ থেকে বিরত থাকা জরুরি। নামাযের সময় মোবাইল বন্ধ রাখা উচিত।</p>
              <p>সমাধান দিয়েছেন: মুফতী সাইদুজ্জামান কাসেমি</p><div class="share">শেয়ার করুন</div></div></div>
            <footer>© Muslim Bangla</footer></body></html>"""
        val a = Parse.article(html, "https://muslimbangla.com/masail/171717/x")
        assertEquals("মসজিদে মোবাইল ব্যবহার", a.title)
        assertTrue(a.paras.any { it.startsWith("মসজিদ আল্লাহর ঘর") })
        assertTrue(a.paras.contains("উত্তর:"))
        assertFalse(a.paras.any { it.contains("অন্য মাসআলা") })
        assertFalse(a.paras.any { it.contains("শেয়ার") })
    }

    @Test fun brText() {
        val html = """<html><body><article><div>প্রশ্ন: ঈদের নামাযের তাকবীর কয়টি?<br>উত্তর: হানাফী মাযহাব অনুযায়ী ঈদের নামাযে অতিরিক্ত ছয় তাকবীর ওয়াজিব। প্রথম রাকাতে তিনটি এবং দ্বিতীয় রাকাতে তিনটি।<br><br>আল্লাহু আলাম</div></article></body></html>"""
        val a = Parse.article(html, "https://www.alkawsar.com/bn/article/1/")
        assertEquals(3, a.paras.size)
    }

    @Test fun wall() {
        assertTrue(Parse.isWall("<html><title>Just a moment...</title></html>"))
        assertFalse(Parse.isWall("<html><body>নামায</body></html>"))
    }

    @Test fun wordsMatchBothSpellings() {
        val t = Parse.words("নামাযে ভুল হলে কী করবো?")
        val q = Parse.words("নামাজে ভুল")
        assertTrue(q.all { w -> t.any { it.contains(w) } })
    }
}
