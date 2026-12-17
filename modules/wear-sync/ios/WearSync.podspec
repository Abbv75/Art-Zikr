Pod::Spec.new do |s|
  s.name           = 'WearSync'
  s.version        = '1.0.0'
  s.summary        = 'WatchConnectivity bridge for Art Zikr (iOS <-> watchOS)'
  s.description    = 'Expo module bridging prayer schedules, Zikr config, and Zikr sessions via WatchConnectivity.'
  s.homepage       = 'https://expo.dev'
  s.license        = 'MIT'
  s.author         = 'Art Zikr'
  s.source         = { :git => '' }
  s.platform       = :ios, '15.1'
  s.swift_version  = '5.9'

  s.dependency 'ExpoModulesCore'
  s.frameworks   = 'WatchConnectivity'
  s.source_files = '*.swift'
end
