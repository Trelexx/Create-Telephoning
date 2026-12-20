-- Create: Computer Energetics directory mirror. The authority for switching remains on the server.
print("Waiting for CEE telephone directory...")
local previous = {}
while true do
    local _, code, rows, mount = os.pullEvent("telephoning_directory")
    if type(code) == "string" and code:match("^%d+$") and type(rows) == "table" then
        local numbers = {}
        for number in pairs(rows) do table.insert(numbers, number) end
        table.sort(numbers)
        local lines = {"number,x,y,z"}
        for _, n in ipairs(numbers) do table.insert(lines,n .. "," .. rows[n]) end
        local text = table.concat(lines,"\n") .. "\n"
        local file = fs.combine(mount or "", "telephone-" .. code .. ".csv")
        if previous[file] ~= text or not fs.exists(file) then
            local ok, err = pcall(function()
                local f = assert(fs.open(file, "w"))
                f.write(text)
                f.close()
            end)
            if ok then
                print(file, #numbers, "lines")
                previous[file] = text
            else
                printError(err)
            end
        end
    end
end
