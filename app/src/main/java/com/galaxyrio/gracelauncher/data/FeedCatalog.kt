package com.galaxyrio.gracelauncher.data

/**
 * Packaged Discover catalogue, by country and category. Every URL comes from
 * a public directory/list checked on 2026-12-31, Spain sections widened 2027-01-01 (see VISTA_LAUNCHER.md for
 * sources and the honest limit: 100 verified feeds per country was not
 * reachable from public directories, so nothing is padded with invented
 * addresses). Adding still validates through the feed resolver.
 */
internal data class CuratedFeed(
    val name: String,
    val url: String,
    val category: String,
    val country: String = "España",
)

internal val CatalogCountries: List<String> = listOf(
    "España", "México", "Argentina", "Francia", "Alemania", "Italia",
    "Reino Unido", "Estados Unidos", "Canadá", "Brasil", "Australia",
    "India", "Japón",
)

internal val CuratedFeeds: List<CuratedFeed> = listOf(
    // España — Noticias
    CuratedFeed("El País", "https://feeds.elpais.com/mrss-s/pages/ep/site/elpais.com/portada", "Noticias"),
    CuratedFeed("El Mundo", "https://e00-elmundo.uecdn.es/elmundo/rss/portada.xml", "Noticias"),
    CuratedFeed("ABC", "https://www.abc.es/rss/2.0/portada/", "Noticias"),
    CuratedFeed("ABC Última hora", "https://www.abc.es/rss/2.0/ultima-hora/", "Noticias"),
    CuratedFeed("La Vanguardia", "https://www.lavanguardia.com/rss/home.xml", "Noticias"),
    CuratedFeed("20minutos", "https://www.20minutos.es/rss/", "Noticias"),
    CuratedFeed("elDiario.es", "https://www.eldiario.es/rss/", "Noticias"),
    CuratedFeed("El Confidencial", "https://rss.elconfidencial.com/espana/", "Noticias"),
    CuratedFeed("RTVE Noticias", "https://api2.rtve.es/rss/temas_noticias.xml", "Noticias"),
    CuratedFeed("Europa Press", "https://www.europapress.es/rss/rss.aspx", "Noticias"),
    CuratedFeed("Público", "https://www.publico.es/rss/", "Noticias"),
    CuratedFeed("infoLibre", "https://www.infolibre.es/rss", "Noticias"),
    CuratedFeed("El Español", "https://www.elespanol.com/rss/", "Noticias"),
    CuratedFeed("La Razón", "https://www.larazon.es/rss/portada.xml", "Noticias"),
    CuratedFeed("El Periódico", "https://www.elperiodico.com/es/rss/rss_portada.xml", "Noticias"),
    CuratedFeed("HuffPost España", "https://www.huffingtonpost.es/feeds/index.xml", "Noticias"),
    CuratedFeed("Euro Weekly News", "https://www.euroweeklynews.com/feed/", "Noticias"),
    CuratedFeed("The Local España", "https://feeds.thelocal.com/rss/es", "Noticias"),
    // España — Economía y deportes
    CuratedFeed("Expansión", "https://e00-expansion.uecdn.es/rss/portada.xml", "Economía"),
    CuratedFeed("Cinco Días", "https://feeds.elpais.com/mrss-s/pages/ep/site/cincodias.elpais.com/portada", "Economía"),
    CuratedFeed("Marca", "https://e00-marca.uecdn.es/rss/portada.xml", "Deportes"),
    // Official front pages: adding resolves the declared feed on device
    // (verified 2027-01-01 that AS and Mundo Deportivo publish RSS; their
    // exact feed addresses are not exposed in public directories, so the
    // resolver discovers them instead of guessing a URL).
    CuratedFeed("AS", "https://as.com/", "Deportes"),
    CuratedFeed("Mundo Deportivo", "https://www.mundodeportivo.com/", "Deportes"),
    CuratedFeed("El País Deportes", "https://feeds.elpais.com/mrss-s/pages/ep/site/elpais.com/section/deportes/portada", "Deportes"),
    CuratedFeed("20minutos Deportes", "https://www.20minutos.es/deportes/", "Deportes"),
    CuratedFeed("ABC Deportes", "https://www.abc.es/deportes/", "Deportes"),
    CuratedFeed("El País Economía", "https://feeds.elpais.com/mrss-s/pages/ep/site/elpais.com/section/economia/portada", "Economía"),
    CuratedFeed("El Economista", "https://www.eleconomista.es/", "Economía"),
    CuratedFeed("El País Cultura", "https://feeds.elpais.com/mrss-s/pages/ep/site/elpais.com/section/cultura/portada", "Cultura"),
    CuratedFeed("El País Ciencia", "https://feeds.elpais.com/mrss-s/pages/ep/site/elpais.com/section/ciencia/portada", "Ciencia"),
    CuratedFeed("El País Salud", "https://elpais.com/salud-y-bienestar/", "Salud"),
    CuratedFeed("MeriStation", "https://as.com/meristation/", "Videojuegos"),
    // España — Tecnología y videojuegos
    CuratedFeed("Xataka", "https://www.xataka.com/feedburner.xml", "Tecnología"),
    CuratedFeed("Genbeta", "https://www.genbeta.com/feedburner.xml", "Tecnología"),
    CuratedFeed("Hipertextual", "https://hipertextual.com/feed/", "Tecnología"),
    CuratedFeed("El País Tecnología", "https://feeds.elpais.com/mrss-s/pages/ep/site/elpais.com/section/tecnologia/portada", "Tecnología"),
    CuratedFeed("Xataka Móvil", "https://feeds.weblogssl.com/xatakamovil", "Tecnología"),
    CuratedFeed("MuyLinux", "https://www.muylinux.com/feed/", "Tecnología"),
    CuratedFeed("Andro4all", "https://www.larazon.es/tecnologia-consumo/?outputType=xml", "Tecnología"),
    CuratedFeed("INCIBE-CERT", "https://www.incibe.es/incibe-cert/alerta-temprana/avisos/feed", "Tecnología"),
    CuratedFeed("Hackplayers", "https://www.hackplayers.com/feeds/posts/default", "Tecnología"),
    CuratedFeed("Vandal", "https://vandal.elespanol.com/xml.cgi", "Videojuegos"),
    CuratedFeed("3DJuegos", "https://www.3djuegos.com/feedburner.xml", "Videojuegos"),
    CuratedFeed("Eurogamer España", "https://www.eurogamer.es/feed", "Videojuegos"),
    // México
    CuratedFeed("Excélsior", "https://www.excelsior.com.mx/rss.xml", "Noticias", "México"),
    CuratedFeed("Reforma", "https://www.reforma.com/rss/portada.xml", "Noticias", "México"),
    CuratedFeed("El Financiero", "https://www.elfinanciero.com.mx/arc/outboundfeeds/rss/?outputType=xml", "Economía", "México"),
    CuratedFeed("El Informador", "https://www.informador.mx/rss/ultimas-noticias.xml", "Noticias", "México"),
    CuratedFeed("24 Horas", "https://www.24-horas.mx/feed/", "Noticias", "México"),
    CuratedFeed("DEBATE", "https://www.debate.com.mx/rss/feed.xml", "Noticias", "México"),
    CuratedFeed("Mexico News Daily", "https://mexiconewsdaily.com/feed/", "Noticias", "México"),
    CuratedFeed("Vanguardia MX", "https://vanguardia.com.mx/rss.xml", "Noticias", "México"),
    // Argentina
    CuratedFeed("Infobae", "https://www.infobae.com/arc/outboundfeeds/rss/", "Noticias", "Argentina"),
    CuratedFeed("Clarín", "https://www.clarin.com/rss/lo-ultimo/", "Noticias", "Argentina"),
    CuratedFeed("La Nación", "https://www.lanacion.com.ar/arc/outboundfeeds/rss/", "Noticias", "Argentina"),
    CuratedFeed("Segu-Info", "https://blog.segu-info.com.ar/feeds/posts/default", "Tecnología", "Argentina"),
    // Francia
    CuratedFeed("Le Monde", "https://www.lemonde.fr/rss/une.xml", "Noticias", "Francia"),
    CuratedFeed("Franceinfo", "https://www.francetvinfo.fr/titres.rss", "Noticias", "Francia"),
    CuratedFeed("France 24", "https://www.france24.com/es/rss", "Noticias", "Francia"),
    CuratedFeed("Mediapart", "https://www.mediapart.fr/articles/feed", "Noticias", "Francia"),
    CuratedFeed("L'Obs", "https://www.nouvelobs.com/a-la-une/rss.xml", "Noticias", "Francia"),
    CuratedFeed("Le Huffington Post", "https://www.huffingtonpost.fr/feeds/index.xml", "Noticias", "Francia"),
    CuratedFeed("Ouest-France", "https://www.ouest-france.fr/rss-en-continu.xml", "Noticias", "Francia"),
    CuratedFeed("La Dépêche", "https://www.ladepeche.fr/rss.xml", "Noticias", "Francia"),
    // Alemania
    CuratedFeed("tagesschau", "https://www.tagesschau.de/xml/rss2", "Noticias", "Alemania"),
    CuratedFeed("FAZ", "https://www.faz.net/rss/aktuell/", "Noticias", "Alemania"),
    CuratedFeed("FOCUS Online", "https://rss.focus.de/fol/XML/rss_folnews.xml", "Noticias", "Alemania"),
    CuratedFeed("DW en español", "https://rss.dw.com/xml/rss-sp-all", "Noticias", "Alemania"),
    CuratedFeed("ZEIT ONLINE", "https://newsfeed.zeit.de/index", "Noticias", "Alemania"),
    // Italia
    CuratedFeed("ANSA", "https://www.ansa.it/sito/ansait_rss.xml", "Noticias", "Italia"),
    CuratedFeed("Fanpage", "https://www.fanpage.it/feed/", "Noticias", "Italia"),
    CuratedFeed("Il Post", "https://www.ilpost.it/feed/", "Noticias", "Italia"),
    CuratedFeed("Internazionale", "https://www.internazionale.it/sitemaps/rss.xml", "Noticias", "Italia"),
    CuratedFeed("Libero Quotidiano", "https://www.liberoquotidiano.it/rss.xml", "Noticias", "Italia"),
    CuratedFeed("Panorama", "https://www.panorama.it/feeds/feed.rss", "Noticias", "Italia"),
    CuratedFeed("The Local Italia", "https://feeds.thelocal.com/rss/it", "Noticias", "Italia"),
    // Reino Unido
    CuratedFeed("BBC Mundo", "https://feeds.bbci.co.uk/mundo/rss.xml", "Noticias", "Reino Unido"),
    CuratedFeed("The Guardian", "https://www.theguardian.com/world/rss", "Noticias", "Reino Unido"),
    CuratedFeed("The Register", "https://www.theregister.com/headlines.atom", "Tecnología", "Reino Unido"),
    CuratedFeed("Simon Willison", "https://simonwillison.net/atom/everything/", "Tecnología", "Reino Unido"),
    // Estados Unidos
    CuratedFeed("CNN en Español", "https://cnnespanol.cnn.com/feed/", "Noticias", "Estados Unidos"),
    CuratedFeed("Ars Technica", "https://feeds.arstechnica.com/arstechnica/index", "Tecnología", "Estados Unidos"),
    CuratedFeed("The Verge", "https://www.theverge.com/rss/index.xml", "Tecnología", "Estados Unidos"),
    CuratedFeed("Hacker News", "https://hnrss.org/frontpage?points=150", "Tecnología", "Estados Unidos"),
    CuratedFeed("GitHub Blog", "https://github.blog/feed/", "Tecnología", "Estados Unidos"),
    CuratedFeed("Cloudflare Blog", "https://blog.cloudflare.com/rss/", "Tecnología", "Estados Unidos"),
    CuratedFeed("Krebs on Security", "https://krebsonsecurity.com/feed/", "Tecnología", "Estados Unidos"),
    CuratedFeed("The Hacker News", "https://feeds.feedburner.com/TheHackersNews", "Tecnología", "Estados Unidos"),
    CuratedFeed("BleepingComputer", "https://www.bleepingcomputer.com/feed/", "Tecnología", "Estados Unidos"),
    // Canadá
    CuratedFeed("CBC Top Stories", "https://www.cbc.ca/cmlink/rss-topstories", "Noticias", "Canadá"),
    CuratedFeed("CTV News", "https://www.ctvnews.ca/rss/ctvnews-ca-top-stories-public-rss-1.822009", "Noticias", "Canadá"),
    CuratedFeed("National Post", "https://nationalpost.com/feed/", "Noticias", "Canadá"),
    CuratedFeed("Toronto Star", "https://www.thestar.com/content/thestar/feed.RSSManagerServlet.articles.topstories.rss", "Noticias", "Canadá"),
    CuratedFeed("La Presse", "https://www.lapresse.ca/actualites/rss", "Noticias", "Canadá"),
    // Brasil
    CuratedFeed("Folha de S.Paulo", "https://feeds.folha.uol.com.br/emcimadahora/rss091.xml", "Noticias", "Brasil"),
    CuratedFeed("R7 Notícias", "https://noticias.r7.com/feed.xml", "Noticias", "Brasil"),
    CuratedFeed("UOL", "https://rss.home.uol.com.br/index.xml", "Noticias", "Brasil"),
    CuratedFeed("The Rio Times", "https://riotimesonline.com/feed/", "Noticias", "Brasil"),
    // Australia
    CuratedFeed("ABC News Australia", "https://www.abc.net.au/news/feed/1948/rss.xml", "Noticias", "Australia"),
    CuratedFeed("Sydney Morning Herald", "https://www.smh.com.au/rss/feed.xml", "Noticias", "Australia"),
    CuratedFeed("The Age", "https://www.theage.com.au/rss/feed.xml", "Noticias", "Australia"),
    CuratedFeed("The Canberra Times", "https://www.canberratimes.com.au/rss.xml", "Noticias", "Australia"),
    CuratedFeed("Crikey", "https://feeds.feedburner.com/com/rCTl", "Noticias", "Australia"),
    // India
    CuratedFeed("Times of India", "https://timesofindia.indiatimes.com/rssfeedstopstories.cms", "Noticias", "India"),
    CuratedFeed("The Hindu", "https://www.thehindu.com/feeder/default.rss", "Noticias", "India"),
    CuratedFeed("NDTV", "https://feeds.feedburner.com/ndtvnews-top-stories", "Noticias", "India"),
    CuratedFeed("India Today", "https://www.indiatoday.in/rss/home", "Noticias", "India"),
    CuratedFeed("The Indian Express", "https://indianexpress.com/print/front-page/feed/", "Noticias", "India"),
    CuratedFeed("Firstpost", "https://www.firstpost.com/rss/india.xml", "Noticias", "India"),
    CuratedFeed("ThePrint", "https://theprint.in/feed/", "Noticias", "India"),
    // Japón
    CuratedFeed("Japan Times", "https://www.japantimes.co.jp/feed/topstories/", "Noticias", "Japón"),
    CuratedFeed("Japan Today", "https://japantoday.com/feed", "Noticias", "Japón"),
    CuratedFeed("Kyodo News", "https://english.kyodonews.net/rss/all.xml", "Noticias", "Japón"),
)
