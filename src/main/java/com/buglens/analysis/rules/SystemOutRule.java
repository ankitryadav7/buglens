package com.buglens.analysis.rules;

import org.springframework.stereotype.Component;

import com.buglens.analysis.RegexRule;
import com.buglens.analysis.Severity;

/** Any call on System.out / System.err: print, println, printf, format, write, append... */
@Component
public class SystemOutRule extends RegexRule {

    public SystemOutRule() {
        super("SYSTEM_OUT", Severity.INFO,
                "System\\.(out|err)\\.\\w+\\s*\\(",
                "System.out/err used. Output cannot be filtered or routed like log output.",
                "Use an SLF4J logger, e.g. log.info(...).");
    }
}
