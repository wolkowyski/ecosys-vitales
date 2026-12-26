package ar.edu.utn.frre.vitales.common;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Row of a "count or add up per id" query. */
public interface CountById {

    Long getId();

    long getTotal();

    static Map<Long, Long> toMap(List<CountById> rows) {
        return rows.stream().collect(Collectors.toMap(CountById::getId, CountById::getTotal));
    }
}
