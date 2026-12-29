# Bitget Reference Map

## Purpose

This document routes Bitget-related external adapter work to the repository reference documents.

## Required References

Start with:

- [docs/reference/bitget/bitget-quickstart.md](../../../reference/bitget/bitget-quickstart.md)
- [docs/reference/bitget/best-practice-guide.md](../../../reference/bitget/best-practice-guide.md)

For market metadata:

- [docs/reference/bitget/bitget-GetInstruments.md](../../../reference/bitget/bitget-GetInstruments.md)
- [docs/reference/bitget/bitget-GetCurrentFundingRate.md](../../../reference/bitget/bitget-GetCurrentFundingRate.md)

For candles and websocket:

- [docs/reference/bitget/Get-History-Candle-Data.md](../../../reference/bitget/Get-History-Candle-Data.md)
- [docs/reference/bitget/websocket/Tickers-channel.md](../../../reference/bitget/websocket/Tickers-channel.md)
- [docs/reference/bitget/websocket/Candlestick-channel.md](../../../reference/bitget/websocket/Candlestick-channel.md)
- [docs/reference/bitget/websocket/PublicTrade-channel.md](../../../reference/bitget/websocket/PublicTrade-channel.md)

## Rule

Bitget raw DTOs and provider-specific reconnect/runtime behavior stay in `backend/external`.
`app` translates external updates into stream/storage-facing calls when leaf modules must cooperate.
