import logging
import time

log = logging.getLogger("ainnovaq.timing")


class Laps:
    def __init__(self, scope):
        self.scope = scope
        self.last = time.perf_counter()

    def mark(self, name):
        now = time.perf_counter()
        log.info("%s.%s %.2fs", self.scope, name, now - self.last)
        self.last = now
