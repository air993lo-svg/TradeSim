package com.example.model

enum class AssetCategory(val label: String, val pluralLabel: String) {
    STOCK("Stock", "Stocks"),
    ETF("ETF", "ETFs"),
    BOND("Bond", "Bonds");

    companion object {
        fun fromRaw(raw: String?): AssetCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: STOCK
    }
}

enum class NasdaqMarketTier(val code: String, val label: String) {
    GLOBAL_SELECT("Q", "Global Select"),
    GLOBAL_MARKET("G", "Global Market"),
    CAPITAL_MARKET("S", "Capital Market"),
    UNKNOWN("", "NASDAQ");

    companion object {
        fun fromCode(code: String?): NasdaqMarketTier = when (code?.trim()?.uppercase()) {
            "Q" -> GLOBAL_SELECT
            "G" -> GLOBAL_MARKET
            "S" -> CAPITAL_MARKET
            else -> UNKNOWN
        }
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
    CLOSED("Market Closed");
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
    val tradingViewInterval: String,
    val aggregateTo4h: Boolean = false
) {
    M1("1m", "1m", "1d", "1"),
    M5("5m", "5m", "5d", "5"),
    M15("15m", "15m", "5d", "15"),
    M30("30m", "30m", "1mo", "30"),
    H1("1h", "60m", "1mo", "60"),
    H4("4h", "60m", "3mo", "240", aggregateTo4h = true),
    D1("1d", "1d", "1y", "D"),
    W1("1w", "1wk", "5y", "W"),
    MN1("1M", "1mo", "10y", "M")
}

enum class MarketSortOption(val label: String) {
    TICKER_ASC("Ticker A–Z"),
    TICKER_DESC("Ticker Z–A"),
    NAME_ASC("Name A–Z"),
    PRICE_DESC("Price High"),
    PRICE_ASC("Price Low"),
    CHANGE_DESC("Top Gainers"),
    CHANGE_ASC("Top Losers")
}

enum class ChangeFilter(val label: String) {
    ALL("All"),
    GAINERS("Gainers"),
    LOSERS("Losers")
}

data class MarketAsset(
    val symbol: String,
    val name: String,
    val category: AssetCategory,
    val exchange: String = "NASDAQ",
    val marketTier: NasdaqMarketTier = NasdaqMarketTier.UNKNOWN,
    val financialStatus: String = "N",
    val roundLotSize: Int = 100,
    val isEtf: Boolean = false,
    val isNextShares: Boolean = false,
    val description: String = "",
    val tradingViewSymbol: String = "NASDAQ:$symbol",
    val yahooSymbol: String = symbol.replace(".", "-"),
    val feeRateBps: Double = 0.0,
    val referencePrice: Double = 0.0
) {
    fun financialStatusLabel(): String = when (financialStatus.trim().uppercase()) {
        "N" -> "Normal"
        "D" -> "Deficient"
        "E" -> "Delinquent"
        "Q" -> "Bankrupt"
        "S" -> "Suspended"
        "G" -> "Deficient & Bankrupt"
        "H" -> "Deficient & Delinquent"
        "J" -> "Delinquent & Bankrupt"
        "K" -> "Deficient, Delinquent & Bankrupt"
        else -> financialStatus.ifBlank { "Normal" }
    }
}

data class DirectorySyncInfo(
    val totalCount: Int = 0,
    val stockCount: Int = 0,
    val etfCount: Int = 0,
    val newListingsCount: Int = 0,
    val delistedCount: Int = 0,
    val fileCreationTime: String = "",
    val lastSyncedMillis: Long = 0L,
    val sourceLabel: String = "Verified Nasdaq Seed (Fallback)",
    val isLiveDirectory: Boolean = false,
    val lastErrorMessage: String? = null
)

enum class QuoteErrorType(val badgeLabel: String, val userMessage: String) {
    RATE_LIMITED("429 LIMIT", "Rate limited by quote provider — retrying shortly"),
    UNSUPPORTED_SYMBOL("NO FEED", "Symbol not supported by Yahoo Finance"),
    NO_DATA("NO QUOTE", "No active market price returned"),
    NETWORK_ERROR("OFFLINE", "Network unavailable — check connection"),
    HTTP_ERROR("API ERR", "Quote provider returned an error"),
    PARSE_ERROR("PARSE ERR", "Invalid quote payload received")
}

data class QuoteFetchFailure(
    val symbol: String,
    val errorType: QuoteErrorType,
    val message: String,
    val httpCode: Int? = null,
    val timestampMillis: Long = System.currentTimeMillis()
)

sealed interface QuoteFetchResult {
    data class Success(val quote: AssetQuote) : QuoteFetchResult
    data class Failure(val failure: QuoteFetchFailure) : QuoteFetchResult
}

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

/**
 * Fallback seed containing strictly verified NASDAQ-listed equities & ETFs
 * used only before the first Nasdaq Trader Symbol Directory sync completes.
 * Bond ETFs (TLT, IEF, BND) carry official ETF=Y and are classified strictly as ETF (never BOND).
 */
object NasdaqFallbackSeed {
    val assets: List<MarketAsset> = listOf(
        MarketAsset("AAPL", "Apple Inc. - Common Stock", AssetCategory.STOCK, "NASDAQ", NasdaqMarketTier.GLOBAL_SELECT, "N", 100, false, false, "Designs, manufactures, and markets smartphones, personal computers, tablets, wearables, and services."),
        MarketAsset("MSFT", "Microsoft Corporation - Common Stock", AssetCategory.STOCK, "NASDAQ", NasdaqMarketTier.GLOBAL_SELECT, "N", 100, false, false, "Develops software, Azure cloud infrastructure, productivity platforms, and gaming systems."),
        MarketAsset("NVDA", "NVIDIA Corporation - Common Stock", AssetCategory.STOCK, "NASDAQ", NasdaqMarketTier.GLOBAL_SELECT, "N", 100, false, false, "Designs GPUs, data center accelerators, and accelerated computing software."),
        MarketAsset("GOOGL", "Alphabet Inc. - Class A Common Stock", AssetCategory.STOCK, "NASDAQ", NasdaqMarketTier.GLOBAL_SELECT, "N", 100, false, false, "Parent company of Google Search, YouTube, Android, Google Cloud, and Waymo."),
        MarketAsset("AMZN", "Amazon.com, Inc. - Common Stock", AssetCategory.STOCK, "NASDAQ", NasdaqMarketTier.GLOBAL_SELECT, "N", 100, false, false, "Global e-commerce, AWS cloud computing, digital streaming, and logistics platform."),
        MarketAsset("META", "Meta Platforms, Inc. - Class A Common Stock", AssetCategory.STOCK, "NASDAQ", NasdaqMarketTier.GLOBAL_SELECT, "N", 100, false, false, "Operates Facebook, Instagram, WhatsApp, Threads, and spatial computing products."),
        MarketAsset("TSLA", "Tesla, Inc. - Common Stock", AssetCategory.STOCK, "NASDAQ", NasdaqMarketTier.GLOBAL_SELECT, "N", 100, false, false, "Designs and builds electric vehicles, battery storage systems, and autonomy software."),
        MarketAsset("AVGO", "Broadcom Inc. - Common Stock", AssetCategory.STOCK, "NASDAQ", NasdaqMarketTier.GLOBAL_SELECT, "N", 100, false, false, "Semiconductor and enterprise infrastructure software leader listed on Nasdaq Global Select."),
        MarketAsset("COST", "Costco Wholesale Corporation - Common Stock", AssetCategory.STOCK, "NASDAQ", NasdaqMarketTier.GLOBAL_SELECT, "N", 100, false, false, "Membership-only warehouse club operator across North America, Europe, and Asia."),
        MarketAsset("NFLX", "Netflix, Inc. - Common Stock", AssetCategory.STOCK, "NASDAQ", NasdaqMarketTier.GLOBAL_SELECT, "N", 100, false, false, "Global subscription streaming entertainment service producing films and series."),
        MarketAsset("AMD", "Advanced Micro Devices, Inc. - Common Stock", AssetCategory.STOCK, "NASDAQ", NasdaqMarketTier.GLOBAL_SELECT, "N", 100, false, false, "Designs CPUs, GPUs, FPGAs, and adaptive computing products for data centers and PCs."),
        MarketAsset("ADBE", "Adobe Inc. - Common Stock", AssetCategory.STOCK, "NASDAQ", NasdaqMarketTier.GLOBAL_SELECT, "N", 100, false, false, "Creative, document, and digital experience software provider."),
        MarketAsset("PEP", "PepsiCo, Inc. - Common Stock", AssetCategory.STOCK, "NASDAQ", NasdaqMarketTier.GLOBAL_SELECT, "N", 100, false, false, "Global food and beverage leader listed on Nasdaq Global Select."),
        MarketAsset("CSCO", "Cisco Systems, Inc. - Common Stock", AssetCategory.STOCK, "NASDAQ", NasdaqMarketTier.GLOBAL_SELECT, "N", 100, false, false, "Enterprise networking, cybersecurity, and collaboration technology company."),
        MarketAsset("INTC", "Intel Corporation - Common Stock", AssetCategory.STOCK, "NASDAQ", NasdaqMarketTier.GLOBAL_SELECT, "N", 100, false, false, "Designs and manufactures microprocessors and foundry semiconductor solutions."),
        MarketAsset("QCOM", "QUALCOMM Incorporated - Common Stock", AssetCategory.STOCK, "NASDAQ", NasdaqMarketTier.GLOBAL_SELECT, "N", 100, false, false, "Wireless communications semiconductors, 5G modems, and mobile platforms."),
        MarketAsset("TXN", "Texas Instruments Incorporated - Common Stock", AssetCategory.STOCK, "NASDAQ", NasdaqMarketTier.GLOBAL_SELECT, "N", 100, false, false, "Analog semiconductors and embedded processing chips for industrial and automotive markets."),
        MarketAsset("TMUS", "T-Mobile US, Inc. - Common Stock", AssetCategory.STOCK, "NASDAQ", NasdaqMarketTier.GLOBAL_SELECT, "N", 100, false, false, "Major U.S. wireless carrier operating nationwide 5G networks."),
        MarketAsset("INTU", "Intuit Inc. - Common Stock", AssetCategory.STOCK, "NASDAQ", NasdaqMarketTier.GLOBAL_SELECT, "N", 100, false, false, "Financial software platform powering TurboTax, QuickBooks, Credit Karma, and Mailchimp."),
        MarketAsset("CMCSA", "Comcast Corporation - Class A Common Stock", AssetCategory.STOCK, "NASDAQ", NasdaqMarketTier.GLOBAL_SELECT, "N", 100, false, false, "Broadband, wireless, media, and entertainment conglomerate."),
        // Verified Nasdaq-listed ETFs (ETF=Y per Nasdaq Symbol Directory)
        MarketAsset("QQQ", "Invesco QQQ Trust, Series 1", AssetCategory.ETF, "NASDAQ", NasdaqMarketTier.GLOBAL_MARKET, "N", 100, true, false, "Nasdaq-listed ETF tracking the Nasdaq-100 Index of 100 largest non-financial Nasdaq companies."),
        MarketAsset("QQQM", "Invesco NASDAQ 100 ETF", AssetCategory.ETF, "NASDAQ", NasdaqMarketTier.GLOBAL_MARKET, "N", 100, true, false, "Low-expense Nasdaq-listed ETF tracking the Nasdaq-100 Index."),
        MarketAsset("TQQQ", "ProShares UltraPro QQQ", AssetCategory.ETF, "NASDAQ", NasdaqMarketTier.GLOBAL_MARKET, "N", 100, true, false, "Leveraged Nasdaq-listed ETF targeting 3x daily performance of the Nasdaq-100 Index."),
        MarketAsset("TLT", "iShares 20+ Year Treasury Bond ETF", AssetCategory.ETF, "NASDAQ", NasdaqMarketTier.GLOBAL_MARKET, "N", 100, true, false, "Nasdaq-listed ETF (ETF=Y) investing in U.S. Treasury bonds maturing in 20+ years. Classified as ETF per official Nasdaq directory."),
        MarketAsset("IEF", "iShares 7-10 Year Treasury Bond ETF", AssetCategory.ETF, "NASDAQ", NasdaqMarketTier.GLOBAL_MARKET, "N", 100, true, false, "Nasdaq-listed ETF (ETF=Y) tracking intermediate-term U.S. Treasury bonds. Classified as ETF per official Nasdaq directory."),
        MarketAsset("SHY", "iShares 1-3 Year Treasury Bond ETF", AssetCategory.ETF, "NASDAQ", NasdaqMarketTier.GLOBAL_MARKET, "N", 100, true, false, "Nasdaq-listed ETF (ETF=Y) tracking short-term U.S. Treasury bonds. Classified as ETF per official Nasdaq directory."),
        MarketAsset("BND", "Vanguard Total Bond Market ETF", AssetCategory.ETF, "NASDAQ", NasdaqMarketTier.GLOBAL_MARKET, "N", 100, true, false, "Nasdaq-listed ETF (ETF=Y) covering the broad U.S. investment-grade taxable bond market. Classified as ETF per official Nasdaq directory."),
        MarketAsset("VGIT", "Vanguard Intermediate-Term Treasury ETF", AssetCategory.ETF, "NASDAQ", NasdaqMarketTier.GLOBAL_MARKET, "N", 100, true, false, "Nasdaq-listed ETF (ETF=Y) tracking intermediate-term U.S. Treasury securities.")
    )
}
