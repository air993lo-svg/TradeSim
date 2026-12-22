package com.example.model

enum class AssetCategory(val label: String, val pluralLabel: String) {
    STOCK("Stock", "Stocks"),
    ETF("ETF", "ETFs"),
    BOND("Bond", "Bonds"),
    CRYPTO("Crypto", "Crypto"),
    INDEX("Index", "Indices");

    companion object {
        fun fromRaw(raw: String?): AssetCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: STOCK
    }
}

enum class DataStatus(val label: String) {
    LIVE("LIVE"),
    DELAYED("DELAYED"),
    CACHED("CACHED"),
    REFERENCE("REF"),
    UNAVAILABLE("OFFLINE");

    companion object {
        fun fromRaw(raw: String?): DataStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: REFERENCE
    }
}

enum class MarketSessionStatus(val label: String) {
    OPEN("Market Open"),
    PRE_MARKET("Pre-Market"),
    AFTER_HOURS("After-Hours"),
    CLOSED("Market Closed"),
    ALWAYS_OPEN("24/7 Live");
}

enum class ChartType(val label: String) {
    CANDLESTICK("Candles"),
    LINE("Line"),
    AREA("Area"),
    TRADINGVIEW("TV Widget")
}

enum class ChartTimeframe(
    val label: String,
    val yahooInterval: String,
    val yahooRange: String,
    val binanceInterval: String,
    val binanceLimit: Int,
    val tradingViewInterval: String,
    val coinbaseGranularitySec: Int,
    val aggregateTo4h: Boolean = false
) {
    M1("1m", "1m", "1d", "1m", 120, "1", 60),
    M5("5m", "5m", "5d", "5m", 120, "5", 300),
    M15("15m", "15m", "5d", "15m", 120, "15", 900),
    M30("30m", "30m", "1mo", "30m", 120, "30", 3600),
    H1("1h", "60m", "1mo", "1h", 120, "60", 3600),
    H4("4h", "60m", "3mo", "4h", 120, "240", 21600, aggregateTo4h = true),
    D1("1d", "1d", "1y", "1d", 120, "D", 86400),
    W1("1w", "1wk", "5y", "1w", 104, "W", 86400),
    MN1("1M", "1mo", "10y", "1M", 80, "M", 86400)
}

data class MarketAsset(
    val symbol: String,
    val name: String,
    val category: AssetCategory,
    val exchange: String,
    val description: String,
    val tradingViewSymbol: String,
    val yahooSymbol: String = symbol,
    val binanceSymbol: String? = null,
    val coinbaseProductId: String? = null,
    val coinGeckoId: String? = null,
    val feeRateBps: Double = 0.0, // e.g., 10.0 = 0.10%
    val referencePrice: Double = 0.0
)

data class AssetQuote(
    val symbol: String,
    val price: Double,
    val previousClose: Double,
    val change: Double,
    val changePercent: Double,
    val dayHigh: Double,
    val dayLow: Double,
    val volume: Double,
    val provider: String,
    val dataStatus: DataStatus,
    val marketSession: MarketSessionStatus,
    val lastUpdatedMillis: Long,
    val sparkline: List<Double> = emptyList()
)

data class CandleStick(
    val timestampMillis: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double
)

object MarketCatalog {
    val defaultAssets: List<MarketAsset> = listOf(
        // Stocks
        MarketAsset(
            symbol = "AAPL",
            name = "Apple Inc.",
            category = AssetCategory.STOCK,
            exchange = "NASDAQ",
            description = "Designs, manufactures, and markets smartphones, personal computers, tablets, wearables, and digital services worldwide.",
            tradingViewSymbol = "NASDAQ:AAPL",
            referencePrice = 229.85
        ),
        MarketAsset(
            symbol = "MSFT",
            name = "Microsoft Corporation",
            category = AssetCategory.STOCK,
            exchange = "NASDAQ",
            description = "Develops software, cloud infrastructure (Azure), AI platforms, productivity tools, and gaming hardware.",
            tradingViewSymbol = "NASDAQ:MSFT",
            referencePrice = 436.20
        ),
        MarketAsset(
            symbol = "NVDA",
            name = "NVIDIA Corporation",
            category = AssetCategory.STOCK,
            exchange = "NASDAQ",
            description = "Leading designer of GPUs, data center AI accelerators, and accelerated computing platforms.",
            tradingViewSymbol = "NASDAQ:NVDA",
            referencePrice = 138.45
        ),
        MarketAsset(
            symbol = "GOOGL",
            name = "Alphabet Inc.",
            category = AssetCategory.STOCK,
            exchange = "NASDAQ",
            description = "Parent company of Google Search, YouTube, Android, Google Cloud, and Waymo.",
            tradingViewSymbol = "NASDAQ:GOOGL",
            referencePrice = 191.30
        ),
        MarketAsset(
            symbol = "AMZN",
            name = "Amazon.com Inc.",
            category = AssetCategory.STOCK,
            exchange = "NASDAQ",
            description = "Global e-commerce marketplace, cloud computing leader (AWS), digital streaming, and logistics.",
            tradingViewSymbol = "NASDAQ:AMZN",
            referencePrice = 224.60
        ),
        MarketAsset(
            symbol = "META",
            name = "Meta Platforms Inc.",
            category = AssetCategory.STOCK,
            exchange = "NASDAQ",
            description = "Operates Facebook, Instagram, WhatsApp, Threads, and virtual/mixed reality technologies.",
            tradingViewSymbol = "NASDAQ:META",
            referencePrice = 612.40
        ),
        MarketAsset(
            symbol = "TSLA",
            name = "Tesla Inc.",
            category = AssetCategory.STOCK,
            exchange = "NASDAQ",
            description = "Designs, builds, and sells electric vehicles, battery energy storage systems, and autonomous driving software.",
            tradingViewSymbol = "NASDAQ:TSLA",
            referencePrice = 418.70
        ),
        MarketAsset(
            symbol = "JPM",
            name = "JPMorgan Chase & Co.",
            category = AssetCategory.STOCK,
            exchange = "NYSE",
            description = "Multinational investment bank and financial services holding company headquartered in New York.",
            tradingViewSymbol = "NYSE:JPM",
            referencePrice = 242.15
        ),
        MarketAsset(
            symbol = "BRK-B",
            name = "Berkshire Hathaway",
            category = AssetCategory.STOCK,
            exchange = "NYSE",
            description = "Diversified holding company spanning insurance, rail transport, energy, manufacturing, and major equity stakes.",
            tradingViewSymbol = "NYSE:BRK.B",
            yahooSymbol = "BRK-B",
            referencePrice = 456.80
        ),
        MarketAsset(
            symbol = "V",
            name = "Visa Inc.",
            category = AssetCategory.STOCK,
            exchange = "NYSE",
            description = "Global digital payments network connecting consumers, merchants, banks, and governments.",
            tradingViewSymbol = "NYSE:V",
            referencePrice = 315.40
        ),

        // ETFs
        MarketAsset(
            symbol = "SPY",
            name = "SPDR S&P 500 ETF Trust",
            category = AssetCategory.ETF,
            exchange = "NYSE ARCA",
            description = "Tracks the S&P 500 Index, representing 500 leading large-cap U.S. publicly traded companies.",
            tradingViewSymbol = "AMEX:SPY",
            referencePrice = 598.35
        ),
        MarketAsset(
            symbol = "QQQ",
            name = "Invesco QQQ Trust",
            category = AssetCategory.ETF,
            exchange = "NASDAQ",
            description = "Tracks the Nasdaq-100 Index, heavily weighted toward innovative technology and growth companies.",
            tradingViewSymbol = "NASDAQ:QQQ",
            referencePrice = 524.10
        ),
        MarketAsset(
            symbol = "VTI",
            name = "Vanguard Total Stock Market",
            category = AssetCategory.ETF,
            exchange = "NYSE ARCA",
            description = "Broad U.S. equity exposure covering small-, mid-, and large-cap companies across growth and value.",
            tradingViewSymbol = "AMEX:VTI",
            referencePrice = 294.75
        ),
        MarketAsset(
            symbol = "VOO",
            name = "Vanguard S&P 500 ETF",
            category = AssetCategory.ETF,
            exchange = "NYSE ARCA",
            description = "Low-cost index ETF tracking the performance of the S&P 500 benchmark index.",
            tradingViewSymbol = "AMEX:VOO",
            referencePrice = 549.20
        ),
        MarketAsset(
            symbol = "GLD",
            name = "SPDR Gold Shares",
            category = AssetCategory.ETF,
            exchange = "NYSE ARCA",
            description = "Physically backed exchange-traded fund designed to mirror the spot price of gold bullion.",
            tradingViewSymbol = "AMEX:GLD",
            referencePrice = 243.60
        ),

        // Bonds / Fixed Income ETFs
        MarketAsset(
            symbol = "TLT",
            name = "iShares 20+ Year Treasury Bond",
            category = AssetCategory.BOND,
            exchange = "NASDAQ",
            description = "Tracks investment-grade U.S. Treasury bonds with remaining maturities greater than 20 years.",
            tradingViewSymbol = "NASDAQ:TLT",
            referencePrice = 89.45
        ),
        MarketAsset(
            symbol = "BND",
            name = "Vanguard Total Bond Market",
            category = AssetCategory.BOND,
            exchange = "NASDAQ",
            description = "Broad investment-grade U.S. taxable fixed-income market including Treasuries, corporate, and MBS bonds.",
            tradingViewSymbol = "NASDAQ:BND",
            referencePrice = 72.30
        ),
        MarketAsset(
            symbol = "IEF",
            name = "iShares 7-10 Year Treasury",
            category = AssetCategory.BOND,
            exchange = "NASDAQ",
            description = "Intermediate-term U.S. government Treasury bond ETF with balanced rate sensitivity.",
            tradingViewSymbol = "NASDAQ:IEF",
            referencePrice = 93.15
        ),
        MarketAsset(
            symbol = "AGG",
            name = "iShares Core U.S. Aggregate Bond",
            category = AssetCategory.BOND,
            exchange = "NYSE ARCA",
            description = "Core fixed-income benchmark tracking the total U.S. investment-grade bond market.",
            tradingViewSymbol = "AMEX:AGG",
            referencePrice = 97.40
        ),

        // Cryptocurrencies (0.10% simulated fee = 10 bps)
        MarketAsset(
            symbol = "BTC-USD",
            name = "Bitcoin",
            category = AssetCategory.CRYPTO,
            exchange = "SPOT",
            description = "Decentralized peer-to-peer digital currency secured by proof-of-work consensus.",
            tradingViewSymbol = "BINANCE:BTCUSDT",
            binanceSymbol = "BTCUSDT",
            coinbaseProductId = "BTC-USD",
            coinGeckoId = "bitcoin",
            feeRateBps = 10.0,
            referencePrice = 96420.50
        ),
        MarketAsset(
            symbol = "ETH-USD",
            name = "Ethereum",
            category = AssetCategory.CRYPTO,
            exchange = "SPOT",
            description = "Leading programmable smart-contract blockchain powering decentralized finance and Web3 applications.",
            tradingViewSymbol = "BINANCE:ETHUSDT",
            binanceSymbol = "ETHUSDT",
            coinbaseProductId = "ETH-USD",
            coinGeckoId = "ethereum",
            feeRateBps = 10.0,
            referencePrice = 3425.80
        ),
        MarketAsset(
            symbol = "SOL-USD",
            name = "Solana",
            category = AssetCategory.CRYPTO,
            exchange = "SPOT",
            description = "High-throughput Layer-1 blockchain built for low-latency decentralized exchanges and consumer apps.",
            tradingViewSymbol = "BINANCE:SOLUSDT",
            binanceSymbol = "SOLUSDT",
            coinbaseProductId = "SOL-USD",
            coinGeckoId = "solana",
            feeRateBps = 10.0,
            referencePrice = 198.40
        ),
        MarketAsset(
            symbol = "XRP-USD",
            name = "XRP",
            category = AssetCategory.CRYPTO,
            exchange = "SPOT",
            description = "Digital asset engineered for fast, low-cost cross-border institutional settlement.",
            tradingViewSymbol = "BINANCE:XRPUSDT",
            binanceSymbol = "XRPUSDT",
            coinbaseProductId = "XRP-USD",
            coinGeckoId = "ripple",
            feeRateBps = 10.0,
            referencePrice = 2.32
        ),
        MarketAsset(
            symbol = "ADA-USD",
            name = "Cardano",
            category = AssetCategory.CRYPTO,
            exchange = "SPOT",
            description = "Peer-reviewed proof-of-stake smart contract platform emphasizing formal verification.",
            tradingViewSymbol = "BINANCE:ADAUSDT",
            binanceSymbol = "ADAUSDT",
            coinbaseProductId = "ADA-USD",
            coinGeckoId = "cardano",
            feeRateBps = 10.0,
            referencePrice = 0.94
        ),

        // Exchange-Traded Indices / Benchmarks
        MarketAsset(
            symbol = "DIA",
            name = "SPDR Dow Jones Industrial ETF",
            category = AssetCategory.INDEX,
            exchange = "NYSE ARCA",
            description = "Tracks the 30 blue-chip U.S. stocks comprising the Dow Jones Industrial Average.",
            tradingViewSymbol = "AMEX:DIA",
            referencePrice = 434.50
        ),
        MarketAsset(
            symbol = "IWM",
            name = "iShares Russell 2000 ETF",
            category = AssetCategory.INDEX,
            exchange = "NYSE ARCA",
            description = "Tracks the Russell 2000 Index, measuring small-capitalization U.S. equity performance.",
            tradingViewSymbol = "AMEX:IWM",
            referencePrice = 227.90
        )
    )

    fun findBySymbol(symbol: String): MarketAsset? =
        defaultAssets.firstOrNull { it.symbol.equals(symbol, ignoreCase = true) }

    fun search(query: String, category: AssetCategory?): List<MarketAsset> {
        val trimmed = query.trim()
        return defaultAssets.filter { asset ->
            val categoryMatch = category == null || asset.category == category
            val queryMatch = trimmed.isEmpty() ||
                asset.symbol.contains(trimmed, ignoreCase = true) ||
                asset.name.contains(trimmed, ignoreCase = true) ||
                asset.exchange.contains(trimmed, ignoreCase = true)
            categoryMatch && queryMatch
        }
    }
}
