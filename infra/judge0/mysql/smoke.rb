# Run with rails runner on an isolated test database, with workers stopped.
raise "Expected MySQL" unless ActiveRecord::Base.connection.adapter_name == "Mysql2"
raise "Seed languages missing" unless Language.exists?
Submission.transaction do
  source = "/* 해달 🦦 */\n" * 10_000
  sample = Submission.create!(language_id: Language.first.id, source_code: source, cpu_time_limit: 1.25)
  sample.update_columns(time: 0.003, wall_time: 0.125, stdout: Base64Service.encode("정답\n"))
  saved = Submission.find_by!(token: sample.token)
  raise "Source truncated" unless saved.source_code == source.b
  raise "Result changed" unless saved.stdout == "정답\n".b
  raise "Timing changed" unless [saved.time, saved.wall_time, saved.cpu_time_limit] == [0.003, 0.125, 1.25]
  session = ActionDispatch::Integration::Session.new(Rails.application)
  session.get("/statistics?invalidate_cache=true", headers: { "X-Auth-Token" => ENV.fetch("AUTHN_TOKEN") })
  raise "Statistics failed: #{session.response.status}" unless session.response.status == 200
  stats = JSON.parse(session.response.body)
  raise "Missing statistics" unless stats.fetch("submissions").fetch("today") > 0 && stats.fetch("database").key?("size_in_bytes")
  puts "MySQL smoke passed: #{Language.count} languages, #{source.bytesize} source bytes"
  raise ActiveRecord::Rollback
end
