// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.preparations;

import HaUI.ImplSolution.dxos.core.api.scheduling.JobLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// Deletes what agents prepared once nobody changed it for the set number of days (at least one),
// used or not.
@Component
public class PreparationCleanup {

  private final JdbcTemplate jdbc;
  private final JobLock lock;
  private final int keepDays;

  public PreparationCleanup(
      JdbcTemplate jdbc, JobLock lock, @Value("${engine.preparations.keep-days:30}") int keepDays) {
    this.jdbc = jdbc;
    this.lock = lock;
    this.keepDays = Math.max(1, keepDays);
  }

  @Scheduled(fixedDelayString = "${engine.preparations.cleanup-ms:3600000}")
  public void run() {
    lock.runIfFree("engine-preparation-cleanup", this::clean);
  }

  int clean() {
    return jdbc.update(
        "DELETE FROM engine.record_preparation WHERE updated_at < now() - make_interval(days => ?)",
        keepDays);
  }
}
