package com.nx.android.feature.switch2

import android.annotation.SuppressLint
import android.graphics.BitmapFactory
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.nx.android.R
import com.nx.android.core.ui.components.CapsuleButton
import com.nx.android.core.ui.theme.NxPalette
import com.nx.android.domain.catalog.ImageData
import com.nx.android.domain.catalog.PosterHit
import com.nx.android.domain.catalog.PosterShape
import com.nx.android.domain.catalog.WebImages
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Google Images inside the poster picker: Google's own results page for the game's box art, where a tap on a picture
 * picks it instead of leaving. The picture picked shows in the shape of the game's case at the foot of the page, filling
 * it or whole ([onUse]'s second argument), and Use sets it.
 *
 * A result's own picture (not Google's small copy) is found from the page itself; when the page does not say where it
 * is, the tap does what it does in a browser - Google opens the picture larger - and a tap on that one picks it. A long
 * press picks whatever picture is under the finger. Links can be followed: a picture on any page is picked the same way.
 */
@Composable
internal fun GoogleImages(
    query: String,
    saving: Boolean,
    onUse: (PosterHit, Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var picked by remember { mutableStateOf<PosterHit?>(null) }
    LaunchedEffect(query) { picked = null }
    var whole by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var web by remember { mutableStateOf<WebView?>(null) }
    BackHandler {
        val w = web
        when {
            picked != null -> picked = null
            w != null && w.canGoBack() -> w.goBack()
            else -> onBack()
        }
    }
    Column(modifier) {
        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            AndroidView(
                factory = { ctx -> imagesView(ctx, onLoading = { loading = it }, onPick = { picked = it }).also { web = it } },
                update = { view ->
                    if (view.tag != query) {
                        view.tag = query
                        view.loadUrl(WebImages.googleUrl(query))
                    }
                },
                onRelease = { it.stopLoading(); it.destroy() },
                modifier = Modifier.fillMaxSize(),
            )
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(3.dp), color = NxPalette.Accent)
        }
        Spacer(Modifier.height(10.dp))
        val hit = picked
        if (hit == null) {
            Text(
                stringResource(R.string.poster_google_hint),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            )
        } else {
            PickedBar(hit, whole, saving, onWhole = { whole = it }, onUse = { onUse(hit, whole) })
        }
    }
}

/** The picture picked, as the game's case will show it, and the button that sets it. */
@Composable
private fun PickedBar(hit: PosterHit, whole: Boolean, saving: Boolean, onWhole: (Boolean) -> Unit, onUse: () -> Unit) {
    val preview by produceState<ImageBitmap?>(null, hit) { value = previewOf(hit) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier.height(92.dp).aspectRatio(PosterShape.RATIO).clip(RoundedCornerShape(5.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(5.dp)),
        ) {
            preview?.let { Image(it, hit.name, Modifier.fillMaxSize(), contentScale = if (whole) ContentScale.Fit else ContentScale.Crop) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (hit.width > 0 && hit.height > 0) "${hit.width} × ${hit.height}" else stringResource(R.string.poster_google_size_unknown),
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Row(Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.07f))) {
                Choice(stringResource(R.string.poster_fill), !whole) { onWhole(false) }
                Choice(stringResource(R.string.poster_whole), whole) { onWhole(true) }
            }
        }
        CapsuleButton(stringResource(if (saving) R.string.poster_google_saving else R.string.poster_google_use), onUse, enabled = !saving)
    }
}

@Composable
private fun Choice(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        fontSize = 12.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) MaterialTheme.colorScheme.onBackground else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

/** The small copy the page already has (in the address itself, or at Google's), else the picture. */
private suspend fun previewOf(hit: PosterHit): ImageBitmap? = withContext(Dispatchers.IO) {
    for (address in listOf(hit.thumb, hit.url).filter { it.isNotEmpty() }.distinct()) {
        val bytes = ImageData.bytes(address) ?: runCatching {
            val conn = URL(address).openConnection() as HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("User-Agent", WebImages.USER_AGENT)
            try { conn.inputStream.use { it.readBytes() } } finally { conn.disconnect() }
        }.getOrNull() ?: continue
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 400) sample *= 2
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?.let { return@withContext it.asImageBitmap() }
    }
    null
}

/** What the page's script calls with the picture tapped. It only proposes one: nothing is set without Use. */
private class Picks(private val view: WebView, private val onPick: (PosterHit) -> Unit) {
    @JavascriptInterface
    fun pick(url: String, thumb: String, width: Int, height: Int, title: String) {
        val address = url.take(4096)
        val small = if (thumb.length <= 2_000_000) thumb else ""
        if (!address.startsWith("http://") && !address.startsWith("https://") && !address.startsWith("data:image/")) return
        view.post { onPick(PosterHit(address, small, title.take(200), "Google", width.coerceAtLeast(0), height.coerceAtLeast(0))) }
    }
}

@SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
private fun imagesView(ctx: android.content.Context, onLoading: (Boolean) -> Unit, onPick: (PosterHit) -> Unit): WebView {
    // the app has other processes; a web view's data folder belongs to one
    runCatching { WebView.setDataDirectorySuffix("posters") }
    return WebView(ctx).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.setGeolocationEnabled(false)
        // Google gives a web view inside an app its plain old page; the browser's own has the results' addresses
        settings.userAgentString = settings.userAgentString.replace("; wv)", ")").replace(Regex("Version/\\S+ "), "")
        addJavascriptInterface(Picks(this, onPick), "marqueePoster")
        webViewClient = object : WebViewClient() {
            // web pages only: a page cannot open another app from here
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                request.url.scheme != "https" && request.url.scheme != "http"

            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) = onLoading(true)

            override fun onPageFinished(view: WebView, url: String?) {
                onLoading(false)
                view.evaluateJavascript(PICK_SCRIPT, null)
            }
        }
        setOnLongClickListener {
            val hit = hitTestResult
            val src = hit.extra
            val image = hit.type == WebView.HitTestResult.IMAGE_TYPE || hit.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
            if (image && src != null) evaluateJavascript("window.__marqueePick && window.__marqueePick(${org.json.JSONObject.quote(src)})", null)
            image
        }
    }
}

/**
 * The page's side of a pick. A tap on a picture looks for its own address: in the link around it (imgurl), in the
 * page's data by the result's id, or in the picture itself when it is not one of Google's small copies. Found: the tap
 * picks it. Not found: the tap goes on to the page.
 */
private val PICK_SCRIPT = """
(function () {
  if (window.__marqueePick) return;
  var small = /gstatic\.com|googleusercontent\.com|google\.com\/images/;
  function plain(u) { try { return JSON.parse('"' + u + '"'); } catch (e) { return u; } }
  function own(img) {
    var a = img.closest && img.closest('a[href*="imgurl="]');
    if (a) {
      try {
        var q = new URL(a.href).searchParams;
        if (q.get('imgurl')) return { u: q.get('imgurl'), w: +q.get('w') || 0, h: +q.get('h') || 0 };
      } catch (e) {}
    }
    var ids = [];
    for (var e = img, i = 0; e && i < 9; e = e.parentElement, i++) {
      ['data-docid', 'data-id', 'data-tbnid', 'data-ref-docid'].forEach(function (n) {
        var v = e.getAttribute && e.getAttribute(n);
        if (v && v.length > 5) ids.push(v);
      });
    }
    if (ids.length) {
      var text = '';
      document.querySelectorAll('script:not([src])').forEach(function (s) { text += s.textContent + '\n'; });
      for (var k = 0; k < ids.length; k++) {
        var at = text.indexOf('"' + ids[k] + '"');
        if (at < 0) continue;
        var re = /\["(https?:[^"]+)",(\d+),(\d+)\]/g, part = text.substr(at, 5000), m;
        while ((m = re.exec(part))) {
          var u = plain(m[1]);
          if (!small.test(u)) return { u: u, w: +m[3], h: +m[2] };
        }
      }
    }
    var src = img.currentSrc || img.src || '';
    if (/^https?:/.test(src) && !small.test(src) && img.naturalWidth >= 240) return { u: src, w: img.naturalWidth, h: img.naturalHeight };
    return null;
  }
  function mark(img) {
    document.querySelectorAll('[data-marquee]').forEach(function (o) { o.style.outline = ''; o.removeAttribute('data-marquee'); });
    img.setAttribute('data-marquee', '1');
    img.style.outline = '4px solid #2D8CF0';
    img.style.outlineOffset = '-4px';
  }
  function send(img, f) {
    mark(img);
    window.marqueePoster.pick(f.u, img.currentSrc || img.src || '', f.w | 0, f.h | 0, img.alt || '');
  }
  window.__marqueePick = function (src) {
    var img = [].slice.call(document.images).filter(function (i) { return i.src === src || i.currentSrc === src; })[0];
    if (img) send(img, own(img) || { u: src, w: img.naturalWidth, h: img.naturalHeight });
  };
  window.addEventListener('click', function (e) {
    var under = document.elementsFromPoint ? document.elementsFromPoint(e.clientX, e.clientY) : [e.target];
    var img = under.filter(function (n) { return n.tagName === 'IMG' && n.width >= 72 && n.height >= 72; })[0];
    if (!img) return;
    var f = own(img);
    if (!f) return;
    e.preventDefault();
    e.stopImmediatePropagation();
    send(img, f);
  }, true);
})();
"""
