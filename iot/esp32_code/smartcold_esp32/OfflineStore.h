// Keeps records in the flash memory of the ESP32 while there is no connection.
// They are saved in numbered files. The oldest file is uploaded first and deleted after its last record
// was confirmed. After a power cut in the middle, a file is sent again: the server ignores duplicates.
#pragma once
#include <LittleFS.h>
#include <vector>

#include "Records.h"

class OfflineStore {
 public:
  // 132 records of 88 bytes fit in 3 blocks of 4 KB. 90 files use 1.1 of the 1.4 MB in the standard
  // memory layout. That is about 11,900 records, or 16 hours with a reading every 5 seconds.
  static const uint32_t RECORDS_PER_FILE = 132;
  static const uint32_t MOST_FILES = 90;

  bool begin() {
    ready = LittleFS.begin(true);  // true = format the memory the first time
    if (!ready) return false;
    LittleFS.mkdir("/q");
    File folder = LittleFS.open("/q");
    for (File file = folder.openNextFile(); file; file = folder.openNextFile()) {
      const char *name = strrchr(file.name(), '/');
      uint32_t number = strtoul(name ? name + 1 : file.name(), nullptr, 10);
      if (number == 0) continue;
      if (first == 0 || number < first) first = number;
      if (number > last) last = number;
    }
    if (first == 0) first = last + 1;
    return true;
  }

  bool empty() const { return first > last; }

  bool add(const std::vector<Record> &records) {
    if (!ready || records.empty()) return false;
    // Never add to a file that is being uploaded or that is full
    if (empty() || (first == last && position > 0) || countIn(last) + records.size() > RECORDS_PER_FILE) last++;
    while (last - first >= MOST_FILES) deleteOldest();
    if (write(records)) return true;
    if (first < last) {  // the memory is full: give up the oldest records
      deleteOldest();
      return write(records);
    }
    return false;
  }

  // Sends up to "most" stored records. "send" returns false when the connection is lost.
  template <typename Send>
  void upload(int most, Send send) {
    while (ready && !empty() && most > 0) {
      File file = LittleFS.open(path(first), "r");
      if (file && file.seek(position * sizeof(Record))) {
        Record record;
        while (most > 0 && file.read((uint8_t *)&record, sizeof record) == sizeof record) {
          if (record.format == RECORD_FORMAT && !send(record)) return;
          position++;
          most--;
        }
        if (most == 0 && position * sizeof(Record) < file.size()) return;
      }
      file.close();
      deleteOldest();
    }
  }

 private:
  static String path(uint32_t number) {
    char name[24];
    snprintf(name, sizeof name, "/q/%08lu.bin", (unsigned long)number);
    return name;
  }

  uint32_t countIn(uint32_t number) {
    File file = LittleFS.open(path(number), "r");
    return file ? file.size() / sizeof(Record) : 0;
  }

  bool write(const std::vector<Record> &records) {
    File file = LittleFS.open(path(last), "a", true);
    if (!file) return false;
    size_t bytes = records.size() * sizeof(Record);
    return file.write((const uint8_t *)records.data(), bytes) == bytes;
  }

  void deleteOldest() {
    LittleFS.remove(path(first));
    first++;
    position = 0;
  }

  bool ready = false;
  uint32_t first = 0;     // oldest file
  uint32_t last = 0;      // newest file
  uint32_t position = 0;  // records of the oldest file that are already sent
};
