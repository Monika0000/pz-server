-- Пустая таблица приходит с сервера как nil, а Lethal Stealth перебирает её без проверки.
if RET_LTS and RET_LTS.LTSSyncProneStatesFromServer then
    local original = RET_LTS.LTSSyncProneStatesFromServer
    RET_LTS.LTSSyncProneStatesFromServer = function(args)
        if args then
            original(args)
        end
    end
end
