package org.example.sources;

import org.example.model.AggregatedRecord;

import java.util.List;
import java.util.Map;

// Контракт любого источника данных: имя для реестра и метод fetch(),
// возвращающий список записей в единой модели.
// Реализуется: MoexCurrencySource, SevenTimerSource, ExchangeRateFunSource.
// Используется: SourceRegistry (хранит), Aggregator (вызывает fetch()).
public interface DataSource {
    String getName();
    List<AggregatedRecord> fetch(Map<String, String> params);
}
