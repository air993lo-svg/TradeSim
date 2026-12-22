package com.example.data

import com.example.model.AssetCategory
import com.example.model.MarketAsset
import com.example.model.NasdaqMarketTier

/**
 * Pure parser for the official Nasdaq Trader Symbol Directory file:
 * https://www.nasdaqtrader.com/dynamic/SymDir/nasdaqlisted.txt
 * Spec: https://www.nasdaqtrader.com/Trader.aspx?id=SymbolDirDefs
 *
 * Columns:
 * 0: Symbol | 1: Security Name | 2: Market Category | 3: Test Issue
 * 4: Financial Status | 5: Round Lot Size | 6: ETF | 7: NextShares
 */
object NasdaqDirectoryParser {

    data class ParseResult(
        val assets: List<MarketAsset>,
        val fileCreationTime: String
    )

    fun parse(rawText: String): ParseResult {
        val lines = rawText.lineSequence()
        val assets = ArrayList<MarketAsset>(5000)
        var fileCreationTime = ""

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("File Creation Time:", ignoreCase = true)) {
                fileCreationTime = line.substringAfter(":").substringBefore("|").trim()
                continue
            }
            if (line.startsWith("Symbol|", ignoreCase = true)) continue

            val parts = line.split('|')
            if (parts.size < 7) continue

            val symbol = parts[0].trim().uppercase()
            val securityName = parts[1].trim()
            val marketCategoryCode = parts[2].trim().uppercase()
            val testIssue = parts[3].trim().uppercase()
            val financialStatus = parts[4].trim().uppercase().ifBlank { "N" }
            val roundLotSize = parts[5].trim().toIntOrNull() ?: 100
            val etfFlag = parts[6].trim().uppercase()
            val nextSharesFlag = parts.getOrNull(7)?.trim()?.uppercase() == "Y"

            // Strictly exclude test securities and malformed symbols
            if (testIssue == "Y") continue
            if (symbol.isEmpty() || securityName.isEmpty()) continue
            if (!symbol.matches(Regex("^[A-Z0-9.\\-]{1,12}$"))) continue

            val isEtf = etfFlag == "Y"
            val category = if (isEtf) AssetCategory.ETF else AssetCategory.STOCK
            val tier = NasdaqMarketTier.fromCode(marketCategoryCode)
            val yahooSymbol = symbol.replace(".", "-")
            val tvSymbol = "NASDAQ:$symbol"

            val tierLabel = if (tier == NasdaqMarketTier.UNKNOWN) "NASDAQ" else "NASDAQ ${tier.label}"
            val description = buildString {
                append(securityName)
                append(" is officially listed on ")
                append(tierLabel)
                append(if (isEtf) " as an exchange-traded fund (ETF=Y)." else " (Common/Equity security, ETF=N).")
                if (financialStatus != "N") {
                    append(" Financial status flag: $financialStatus.")
                }
            }

            assets.add(
                MarketAsset(
                    symbol = symbol,
                    name = securityName,
                    category = category,
                    exchange = "NASDAQ",
                    marketTier = tier,
                    financialStatus = financialStatus,
                    roundLotSize = roundLotSize,
                    isEtf = isEtf,
                    isNextShares = nextSharesFlag,
                    description = description,
                    tradingViewSymbol = tvSymbol,
                    yahooSymbol = yahooSymbol,
                    feeRateBps = 0.0,
                    referencePrice = 0.0
                )
            )
        }

        return ParseResult(
            assets = assets.distinctBy { it.symbol },
            fileCreationTime = fileCreationTime
        )
    }
}
