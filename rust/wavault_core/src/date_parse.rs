use std::str::FromStr;

use chrono::{FixedOffset, NaiveDate, NaiveDateTime, NaiveTime, TimeZone};
use chrono_tz::Tz;

pub fn is_invisible(c: char) -> bool {
    matches!(
        c,
        '\u{200E}'
            | '\u{200F}'
            | '\u{FEFF}'
            | '\u{202A}'..='\u{202E}'
            | '\u{2066}'..='\u{2069}'
    )
}

pub fn strip_invisible(input: &str) -> String {
    input.chars().filter(|&c| !is_invisible(c)).collect()
}

pub fn normalize_timestamp(raw: &str) -> String {
    let mut collapsed = String::with_capacity(raw.len());
    let mut prev_space = true;
    for ch in raw.chars() {
        if is_invisible(ch) {
            continue;
        }
        if ch == ',' || ch == '\u{202F}' || ch == '\u{00A0}' || ch.is_whitespace() {
            if !prev_space {
                collapsed.push(' ');
                prev_space = true;
            }
        } else {
            collapsed.push(ch);
            prev_space = false;
        }
    }
    let trimmed = collapsed.trim_end();
    if let Some((prefix, am_pm)) = split_trailing_am_pm(trimmed) {
        format!("{} {}", prefix.trim_end(), am_pm)
    } else {
        trimmed.to_string()
    }
}

fn split_trailing_am_pm(value: &str) -> Option<(&str, &'static str)> {
    let lower = value.to_ascii_lowercase();
    for (suffix, normalized) in [
        ("a.m.", "AM"),
        ("p.m.", "PM"),
        ("am", "AM"),
        ("pm", "PM"),
    ] {
        if lower.ends_with(suffix) {
            let split_idx = value.len() - suffix.len();
            return Some((&value[..split_idx], normalized));
        }
    }
    None
}

pub fn parse_to_epoch_millis(raw: &str, zone_id: &str, prefer_month_first: bool) -> Option<i64> {
    let normalized = normalize_timestamp(raw);
    if normalized.is_empty() {
        return None;
    }

    let parts: Vec<&str> = normalized.split(' ').collect();
    if parts.len() != 2 && parts.len() != 3 {
        return None;
    }

    let date_str = parts[0];
    let time_str = parts[1];
    let am_pm = if parts.len() == 3 {
        match parts[2] {
            "AM" => Some(false),
            "PM" => Some(true),
            _ => return None,
        }
    } else {
        None
    };

    let (time_sep, hour, minute, second) = parse_time_parts(time_str)?;
    let naive_dt = if prefer_month_first {
        parse_month_first(date_str, time_sep, hour, minute, second, am_pm)
            .or_else(|| parse_day_first(date_str, time_sep, hour, minute, second, am_pm))
    } else {
        parse_day_first(date_str, time_sep, hour, minute, second, am_pm)
            .or_else(|| parse_month_first(date_str, time_sep, hour, minute, second, am_pm))
    }?;

    Some(resolve_zone_millis(naive_dt, zone_id))
}

fn parse_time_parts(time_str: &str) -> Option<(char, u32, u32, Option<u32>)> {
    let sep = if time_str.contains(':') && !time_str.contains('.') {
        ':'
    } else if time_str.contains('.') && !time_str.contains(':') {
        '.'
    } else {
        return None;
    };

    let parts: Vec<&str> = time_str.split(sep).collect();
    if parts.len() != 2 && parts.len() != 3 {
        return None;
    }
    if !(1..=2).contains(&parts[0].len()) || parts[1].len() != 2 {
        return None;
    }
    if parts.len() == 3 && parts[2].len() != 2 {
        return None;
    }

    let hour: u32 = parse_ascii_digits(parts[0])?;
    let minute: u32 = parse_ascii_digits(parts[1])?;
    let second: Option<u32> = if parts.len() == 3 {
        Some(parse_ascii_digits(parts[2])?)
    } else {
        None
    };
    Some((sep, hour, minute, second))
}

fn parse_day_first(
    date_str: &str,
    _time_sep: char,
    hour: u32,
    minute: u32,
    second: Option<u32>,
    am_pm: Option<bool>,
) -> Option<NaiveDateTime> {
    if let Some((d, m, y)) = parse_dmy(date_str, '/') {
        return build_naive_dt(y, m, d, hour, minute, second, am_pm);
    }
    if let Some((d, m, y, is_four_digit_year)) = parse_dmy_with_width(date_str, '.') {
        if am_pm.is_none() && (is_four_digit_year || _time_sep == ':') {
            return build_naive_dt(y, m, d, hour, minute, second, None);
        }
    }
    if let Some((y, m, d)) = parse_ymd(date_str, '-') {
        if _time_sep == ':' {
            return build_naive_dt(y, m, d, hour, minute, second, am_pm);
        }
    }
    None
}

fn parse_month_first(
    date_str: &str,
    time_sep: char,
    hour: u32,
    minute: u32,
    second: Option<u32>,
    am_pm: Option<bool>,
) -> Option<NaiveDateTime> {
    let (m, d, y, is_four_digit_year) = parse_dmy_with_width(date_str, '/')?;
    if is_four_digit_year && time_sep == '.' {
        return None;
    }
    if am_pm.is_none() && time_sep == '.' {
        return None;
    }
    build_naive_dt(y, m, d, hour, minute, second, am_pm)
}

fn parse_dmy(date_str: &str, sep: char) -> Option<(u32, u32, i32)> {
    let (a, b, y, _) = parse_dmy_with_width(date_str, sep)?;
    Some((a, b, y))
}

fn parse_dmy_with_width(date_str: &str, sep: char) -> Option<(u32, u32, i32, bool)> {
    let parts: Vec<&str> = date_str.split(sep).collect();
    if parts.len() != 3 {
        return None;
    }
    if !(1..=2).contains(&parts[0].len()) || !(1..=2).contains(&parts[1].len()) {
        return None;
    }
    let is_four_digit = match parts[2].len() {
        4 => true,
        2 => false,
        _ => return None,
    };
    let first = parse_ascii_digits(parts[0])?;
    let second = parse_ascii_digits(parts[1])?;
    let raw_year = parse_ascii_digits(parts[2])? as i32;
    let year = if is_four_digit { raw_year } else { 2000 + raw_year };
    Some((first, second, year, is_four_digit))
}

fn parse_ymd(date_str: &str, sep: char) -> Option<(i32, u32, u32)> {
    let parts: Vec<&str> = date_str.split(sep).collect();
    if parts.len() != 3 {
        return None;
    }
    if parts[0].len() != 4 || !(1..=2).contains(&parts[1].len()) || !(1..=2).contains(&parts[2].len()) {
        return None;
    }
    let year = parse_ascii_digits(parts[0])? as i32;
    let month = parse_ascii_digits(parts[1])?;
    let day = parse_ascii_digits(parts[2])?;
    Some((year, month, day))
}

fn build_naive_dt(
    year: i32,
    month: u32,
    day: u32,
    hour: u32,
    minute: u32,
    second: Option<u32>,
    am_pm: Option<bool>,
) -> Option<NaiveDateTime> {
    let hour_24 = match am_pm {
        Some(is_pm) => {
            if !(1..=12).contains(&hour) {
                return None;
            }
            match (hour, is_pm) {
                (12, false) => 0,
                (12, true) => 12,
                (h, true) => h + 12,
                (h, false) => h,
            }
        }
        None => {
            if hour > 23 {
                return None;
            }
            hour
        }
    };
    let date = NaiveDate::from_ymd_opt(year, month, day)?;
    let time = NaiveTime::from_hms_opt(hour_24, minute, second.unwrap_or(0))?;
    Some(NaiveDateTime::new(date, time))
}

fn parse_ascii_digits(s: &str) -> Option<u32> {
    if s.is_empty() || !s.bytes().all(|b| b.is_ascii_digit()) {
        return None;
    }
    s.parse::<u32>().ok()
}

fn resolve_zone_millis(naive: NaiveDateTime, zone_id: &str) -> i64 {
    let trimmed = zone_id.trim();
    if trimmed.is_empty()
        || trimmed.eq_ignore_ascii_case("Z")
        || trimmed.eq_ignore_ascii_case("UTC")
        || trimmed.eq_ignore_ascii_case("GMT")
    {
        return naive.and_utc().timestamp_millis();
    }

    if let Ok(tz) = Tz::from_str(trimmed) {
        let local = tz.from_local_datetime(&naive);
        if let Some(dt) = local.single().or_else(|| local.earliest()).or_else(|| local.latest()) {
            return dt.timestamp_millis();
        }
    }

    if let Some(offset) = parse_fixed_offset(trimmed) {
        let local = offset.from_local_datetime(&naive);
        if let Some(dt) = local.single().or_else(|| local.earliest()).or_else(|| local.latest()) {
            return dt.timestamp_millis();
        }
    }

    naive.and_utc().timestamp_millis()
}

fn parse_fixed_offset(zone_id: &str) -> Option<FixedOffset> {
    let stripped = zone_id
        .strip_prefix("GMT")
        .or_else(|| zone_id.strip_prefix("UTC"))
        .unwrap_or(zone_id);
    if stripped.is_empty() {
        return FixedOffset::east_opt(0);
    }
    let sign = match stripped.as_bytes()[0] {
        b'+' => 1,
        b'-' => -1,
        _ => return None,
    };
    let rest = &stripped[1..];
    let (hours, minutes): (i32, i32) = if let Some((h, m)) = rest.split_once(':') {
        (h.parse().ok()?, m.parse().ok()?)
    } else if rest.len() == 4 {
        (rest[..2].parse().ok()?, rest[2..].parse().ok()?)
    } else if rest.len() == 1 || rest.len() == 2 {
        (rest.parse().ok()?, 0)
    } else {
        return None;
    };
    if hours > 18 || minutes > 59 {
        return None;
    }
    let total_secs = sign * (hours * 3600 + minutes * 60);
    FixedOffset::east_opt(total_secs)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn expected_epoch(year: i32, month: u32, day: u32, hour: u32, minute: u32, second: u32) -> i64 {
        NaiveDate::from_ymd_opt(year, month, day)
            .unwrap()
            .and_hms_opt(hour, minute, second)
            .unwrap()
            .and_utc()
            .timestamp_millis()
    }

    #[test]
    fn parse_to_epoch_millis_supports_12_android_and_ios_formats() {
        let cases = [
            ("25/12/2024, 14:30", expected_epoch(2024, 12, 25, 14, 30, 0)),
            ("25/12/2024 14.30", expected_epoch(2024, 12, 25, 14, 30, 0)),
            ("25/12/24, 14.30.45", expected_epoch(2024, 12, 25, 14, 30, 45)),
            ("05/01/2025, 08:05:09", expected_epoch(2025, 1, 5, 8, 5, 9)),
            ("12/25/24, 2:30\u{202F}PM", expected_epoch(2024, 12, 25, 14, 30, 0)),
            ("1/15/2025, 12:05:30\u{202F}AM", expected_epoch(2025, 1, 15, 0, 5, 30)),
            ("05/01/24, 9:15 a.m.", expected_epoch(2024, 1, 5, 9, 15, 0)),
            ("25/12/2024, 7:45\u{00A0}p.m.", expected_epoch(2024, 12, 25, 19, 45, 0)),
            ("25.12.2024, 23:59", expected_epoch(2024, 12, 25, 23, 59, 0)),
            ("2024-12-25 18:05:12", expected_epoch(2024, 12, 25, 18, 5, 12)),
            ("5/1/24, 3.05 pm", expected_epoch(2024, 1, 5, 15, 5, 0)),
            ("\u{FEFF}\u{200E}25/12/2024, 06:00\u{200F}", expected_epoch(2024, 12, 25, 6, 0, 0)),
        ];

        for (raw, expected) in cases {
            let parsed = parse_to_epoch_millis(raw, "UTC", false);
            assert_eq!(parsed, Some(expected), "Mismatch for '{raw}'");
        }

        assert_eq!(
            parse_to_epoch_millis("1/5/2025, 12:05:30\u{202F}AM", "UTC", true),
            Some(expected_epoch(2025, 1, 5, 0, 5, 30))
        );
    }

    #[test]
    fn parse_to_epoch_millis_handles_iana_and_fixed_offset_and_invalid() {
        // 2024-12-25 14:30 Asia/Jakarta (UTC+7) == 07:30 UTC
        assert_eq!(
            parse_to_epoch_millis("25/12/2024, 14:30", "Asia/Jakarta", false),
            Some(expected_epoch(2024, 12, 25, 7, 30, 0))
        );
        assert_eq!(
            parse_to_epoch_millis("25/12/2024, 14:30", "GMT+07:00", false),
            Some(expected_epoch(2024, 12, 25, 7, 30, 0))
        );
        assert_eq!(parse_to_epoch_millis("", "UTC", false), None);
        assert_eq!(parse_to_epoch_millis("not a timestamp", "UTC", false), None);
    }
}
