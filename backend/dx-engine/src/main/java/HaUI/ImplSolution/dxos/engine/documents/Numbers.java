// SPDX-FileCopyrightText: 2026 HaUI-ImplSolution
// SPDX-License-Identifier: Apache-2.0
package HaUI.ImplSolution.dxos.engine.documents;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// How a printed paper writes a number: grouped as on the screen, or read out in Vietnamese words as
// a voucher states an amount.
final class Numbers {

  private static final String[] DIGITS = {
    "không", "một", "hai", "ba", "bốn", "năm", "sáu", "bảy", "tám", "chín"
  };
  private static final BigInteger BILLION = BigInteger.valueOf(1_000_000_000);

  private Numbers() {}

  // 2100000.5 is written 2.100.000,5 with every decimal it has.
  static String grouped(BigDecimal number) {
    DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.ROOT);
    symbols.setGroupingSeparator('.');
    symbols.setDecimalSeparator(',');
    DecimalFormat format = new DecimalFormat("#,##0", symbols);
    format.setMaximumFractionDigits(Math.max(0, number.stripTrailingZeros().scale()));
    return format.format(number);
  }

  // 1005000 is read "Một triệu không trăm linh năm nghìn"; decimals are read digit by digit.
  static String words(BigDecimal number) {
    BigDecimal plain = number.stripTrailingZeros();
    BigInteger whole = plain.abs().toBigInteger();
    StringBuilder out = new StringBuilder(plain.signum() < 0 ? "âm " : "");
    out.append(whole.signum() == 0 ? DIGITS[0] : read(whole, false));
    if (plain.scale() > 0) {
      out.append(" phẩy");
      String decimals = plain.abs().remainder(BigDecimal.ONE).toPlainString().substring(2);
      decimals.chars().forEach(digit -> out.append(' ').append(DIGITS[digit - '0']));
    }
    out.setCharAt(0, Character.toUpperCase(out.charAt(0)));
    return out.toString();
  }

  // follows: a higher part was read before, so a group says its hundreds even when it has none.
  private static String read(BigInteger number, boolean follows) {
    if (number.compareTo(BILLION) >= 0) {
      BigInteger[] parts = number.divideAndRemainder(BILLION);
      String high = read(parts[0], follows) + " tỷ";
      return parts[1].signum() == 0 ? high : high + " " + read(parts[1], true);
    }
    int value = number.intValue();
    int[] groups = {value / 1_000_000, value / 1000 % 1000, value % 1000};
    String[] units = {" triệu", " nghìn", ""};
    List<String> read = new ArrayList<>();
    for (int i = 0; i < groups.length; i++) {
      if (groups[i] > 0) {
        read.add(group(groups[i], follows || !read.isEmpty()) + units[i]);
      }
    }
    return String.join(" ", read);
  }

  private static String group(int value, boolean follows) {
    int hundreds = value / 100;
    int tens = value / 10 % 10;
    int ones = value % 10;
    List<String> read = new ArrayList<>();
    if (follows || hundreds > 0) {
      read.add(DIGITS[hundreds] + " trăm");
    }
    if (tens > 1) {
      read.add(DIGITS[tens] + " mươi");
    } else if (tens == 1) {
      read.add("mười");
    } else if (ones > 0 && !read.isEmpty()) {
      read.add("linh");
    }
    if (ones == 1 && tens > 1) {
      read.add("mốt");
    } else if (ones == 5 && tens > 0) {
      read.add("lăm");
    } else if (ones > 0) {
      read.add(DIGITS[ones]);
    }
    return String.join(" ", read);
  }
}
