# Apply only to Judge0 CE 1.13.1. Fail the build on upstream drift.
def edit(path)
  original = File.read(path)
  updated = yield original.dup
  raise "Unexpected Judge0 file: #{path}" if updated == original
  File.write(path, updated)
end

edit("Gemfile") { |s| s.sub(/^gem 'pg'.*$/, "gem 'mysql2', '0.5.6'") }
edit("Gemfile.lock") do |s|
  s.sub("    pg (1.2.3)", "    mysql2 (0.5.6)").sub("  pg (~> 1.2.2)", "  mysql2 (= 0.5.6)")
end
edit("scripts/load-config") { |s| s.gsub(/^export POSTGRES_.*\n/, "") }
# The MySQL entrypoint creates the database. Do not serve before migrations succeed.
edit("scripts/server") do |s|
  s.sub("rails db:create db:migrate db:seed", "rails db:migrate db:seed || exit 1")
end
%w[server workers].each do |script|
  edit("scripts/#{script}") { |s| s.sub("sudo tee /api/environment", "sudo tee /api/environment >/dev/null") }
end

# MySQL defaults DECIMAL to scale zero and TEXT/BLOB to 64 KiB.
Dir["db/migrate/*.rb"].each do |path|
  sql = File.read(path)
  sql.gsub!(/:decimal$/, ':decimal, precision: 20, scale: 9')
  sql.gsub!(/^(\s*t\.text :\w+|.*?, :(?:binary|text))$/, '\1, limit: 16_777_215')
  sql.gsub!(/:(compiler_options|command_line_arguments), :string$/, ':\1, :string, limit: 512')
  sql.gsub!(":bool,", ":boolean,")
  sql.gsub!(/^(\s*t\.datetime :\w+)$/, '\1, precision: 6')
  File.write(path, sql)
end

edit("app/controllers/info_controller.rb") do |s|
  s.gsub!("created_at::DATE", "DATE(created_at)")
  s.sub!(/database_size = ActiveRecord::Base.connection.execute.*?\.to_a\[0\]/m, <<~'SQL'.strip)
    database_size = ActiveRecord::Base.connection.select_value(
      "SELECT COALESCE(SUM(data_length + index_length), 0)
       FROM information_schema.tables WHERE table_schema = DATABASE()"
    ).to_i
  SQL
  s.sub!('database_size["size_pretty"]', 'ActiveSupport::NumberHelper.number_to_human_size(database_size)')
  s.sub!('database_size["size_in_bytes"]', 'database_size')
  raise "PostgreSQL statistics remain" if s.include?("pg_database_size")
  s
end
