# Read only trusted JSON lines exported by export.sql. Avoid Judge0's Base64 setters.
class StoredClient < ActiveRecord::Base
  self.table_name = "clients"
end

class StoredSubmission < ActiveRecord::Base
  self.table_name = "submissions"
end

raise "Expected MySQL" unless ActiveRecord::Base.connection.adapter_name == "Mysql2"
ActiveRecord::Base.logger = nil
counts = JSON.parse(STDIN.readline)
ActiveRecord::Base.transaction do
  [StoredClient, StoredSubmission].each do |model|
    raise "#{model.table_name} is not empty" if model.exists?
    count = counts.fetch(model.table_name)
    count.times do
      row = JSON.parse(STDIN.readline, decimal_class: BigDecimal)
      raise "Schema mismatch" unless row.keys.sort == model.column_names.sort
      if row["additional_files"]
        hex = row.fetch("additional_files")
        raise "Expected hex bytea" unless hex.match?(/\A\\x(?:[0-9a-f]{2})*\z/)
        row["additional_files"] = [hex[2..]].pack("H*")
      end
      raise "Drain the queue first" if [1, 2].include?(row["status_id"])
      model.create!(row)
    end
    raise "Count mismatch" unless model.count == count
  end
  raise "Unexpected trailing data" unless STDIN.eof?
end
puts "Imported #{counts.inspect}"
