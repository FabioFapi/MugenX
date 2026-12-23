package eu.kanade.tachiyomi.animesource.online

import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.util.asJsoup
import okhttp3.Response
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/** An HTTP source described by CSS selectors over the HTML pages (Jsoup). */
@Suppress("unused")
abstract class ParsedAnimeHttpSource : AnimeHttpSource() {
    override fun popularAnimeParse(response: Response): AnimesPage =
        page(response, popularAnimeSelector(), popularAnimeNextPageSelector(), ::popularAnimeFromElement)

    protected abstract fun popularAnimeSelector(): String

    protected abstract fun popularAnimeFromElement(element: Element): SAnime

    protected abstract fun popularAnimeNextPageSelector(): String?

    override fun searchAnimeParse(response: Response): AnimesPage =
        page(response, searchAnimeSelector(), searchAnimeNextPageSelector(), ::searchAnimeFromElement)

    protected abstract fun searchAnimeSelector(): String

    protected abstract fun searchAnimeFromElement(element: Element): SAnime

    protected abstract fun searchAnimeNextPageSelector(): String?

    override fun latestUpdatesParse(response: Response): AnimesPage =
        page(response, latestUpdatesSelector(), latestUpdatesNextPageSelector(), ::latestUpdatesFromElement)

    protected abstract fun latestUpdatesSelector(): String

    protected abstract fun latestUpdatesFromElement(element: Element): SAnime

    protected abstract fun latestUpdatesNextPageSelector(): String?

    override fun animeDetailsParse(response: Response): SAnime = animeDetailsParse(response.asJsoup())

    protected abstract fun animeDetailsParse(document: Document): SAnime

    override fun episodeListParse(response: Response): List<SEpisode> =
        response.asJsoup().select(episodeListSelector()).map { episodeFromElement(it) }

    protected abstract fun episodeListSelector(): String

    protected abstract fun episodeFromElement(element: Element): SEpisode

    override fun seasonListParse(response: Response): List<SAnime> =
        response.asJsoup().select(seasonListSelector()).map { seasonFromElement(it) }

    protected open fun seasonListSelector(): String = throw UnsupportedOperationException()

    protected open fun seasonFromElement(element: Element): SAnime = throw UnsupportedOperationException()

    override fun hosterListParse(response: Response): List<Hoster> =
        response.asJsoup().select(hosterListSelector()).map { hosterFromElement(it) }

    protected open fun hosterListSelector(): String = throw UnsupportedOperationException()

    protected open fun hosterFromElement(element: Element): Hoster = throw UnsupportedOperationException()

    override fun videoListParse(response: Response): List<Video> =
        response.asJsoup().select(videoListSelector()).map { videoFromElement(it) }

    protected abstract fun videoListSelector(): String

    protected abstract fun videoFromElement(element: Element): Video

    override fun videoUrlParse(response: Response): String = videoUrlParse(response.asJsoup())

    protected abstract fun videoUrlParse(document: Document): String

    private fun page(response: Response, selector: String, nextSelector: String?, parse: (Element) -> SAnime): AnimesPage {
        val document = response.asJsoup()
        val animes = document.select(selector).map(parse)
        val hasNextPage = nextSelector?.let { document.select(it).first() } != null
        return AnimesPage(animes, hasNextPage)
    }
}
